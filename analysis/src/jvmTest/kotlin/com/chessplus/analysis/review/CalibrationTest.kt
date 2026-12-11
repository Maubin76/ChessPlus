package com.chessplus.analysis.review

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.engine.UciEngine
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.rules.kStandardFen
import com.github.bhlangonijr.chesslib.move.MoveList
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/**
 * Calibrage : compare la précision calculée par ChessPlus (code repris d'AnalyzePlus) à celle de Chess.com, donnée par
 * l'API officielle pour les parties déjà passées au bilan. Deux jeux de parties :
 * calibration-games.tsv (Hikaru et ses adversaires, 2700 à 3500) et calibration-games-1200.tsv
 * (parties anonymisées de joueurs vers 1200 : identifiants remplacés par des numéros neutres).
 *
 * Les analyses sont gardées dans build/calibration-cache : seule la première exécution a besoin
 * du moteur (variable STOCKFISH_CALIBRATION, commande d'un Stockfish rapide du PC, pas
 * d'émulation). Les résultats sont écrits dans build/calibration.log, sans rien vérifier.
 */
class CalibrationTest {
	companion object {
		/** Jeux de parties de calibrage présents dans les ressources de test. */
		private val kFiles = listOf("calibration-games.tsv", "calibration-games-1200.tsv").filter { CalibrationTest::class.java.getResource("/$it") != null }

		/** Dossier des analyses gardées. */
		private val kCacheDir = File("build/calibration-cache")

		/** Journal des résultats. */
		private val kLog = File("build/calibration.log")
	}

	/**
	 * Partie du fichier de calibrage.
	 *
	 * @property id identifiant Chess.com, ou numéro neutre pour une partie anonymisée.
	 * @property whiteAccuracy précision des blancs selon Chess.com.
	 * @property blackAccuracy précision des noirs selon Chess.com.
	 * @property whiteRating classement des blancs.
	 * @property blackRating classement des noirs.
	 * @property sans coups en notation algébrique.
	 */
	private data class Sample(
		val id: String,
		val whiteAccuracy: Double,
		val blackAccuracy: Double,
		val whiteRating: Int,
		val blackRating: Int,
		val sans: List<String>,
	)

	/**
	 * Lit un fichier de calibrage.
	 *
	 * @param inFile nom du fichier dans les ressources de test.
	 * @return les parties.
	 */
	private fun samples(inFile: String): List<Sample> =
		javaClass.getResource("/$inFile")!!.readText().lines().drop(1).filter { it.isNotBlank() }.map { vLine ->
			val vColumns = vLine.split('\t')
			Sample(vColumns[0], vColumns[1].toDouble(), vColumns[2].toDouble(), vColumns[3].toInt(), vColumns[4].toInt(), vColumns[5].split(' '))
		}

	/**
	 * Construit la partie d'un échantillon.
	 *
	 * @param inSample échantillon.
	 * @return la partie.
	 */
	private fun game(inSample: Sample): Game {
		val vMoves = MoveList(kStandardFen)
		inSample.sans.forEach { vMoves.addSanMove(it, true, true) }
		val vUci = vMoves.map { it.toString().lowercase() }
		return Game(
			inSample.id.toLongOrNull() ?: 0L, "", Player("W", inSample.whiteRating, null), Player("B", inSample.blackRating, null),
			"*", null, null, null, null, kStandardFen, GameReplay.replay(kStandardFen, vUci),
		)
	}

	/**
	 * Écrit une évaluation : « c35 » (centièmes de pion), « mw3 » (mat donné en 3), « ml0 » (mat subi).
	 *
	 * @param inScore évaluation.
	 * @return le texte.
	 */
	private fun encode(inScore: Score): String = when (inScore) {
		is Score.Centipawns -> "c${inScore.value}"
		is Score.Mate -> "m${if (inScore.winning) "w" else "l"}${inScore.moves}"
	}

	/**
	 * Lit une évaluation écrite par [encode].
	 *
	 * @param inText texte.
	 * @return l'évaluation.
	 */
	private fun decode(inText: String): Score =
		if (inText[0] == 'c') Score.Centipawns(inText.substring(1).toInt()) else Score.Mate(inText.substring(2).toInt(), inText[1] == 'w')

	/**
	 * Fichier de cache d'une partie.
	 *
	 * @param inId identifiant de la partie.
	 * @return le fichier.
	 */
	private fun cacheFile(inId: String): File = File(kCacheDir, "$inId.txt")

	/**
	 * Enregistre l'analyse d'une partie : une ligne par position, meilleur coup puis lignes de jeu
	 * (rang, profondeur, évaluation, premier coup).
	 *
	 * @param inId identifiant de la partie.
	 * @param inAnalysis analyse.
	 */
	private fun save(inId: String, inAnalysis: List<PositionAnalysis>) {
		kCacheDir.mkdirs()
		cacheFile(inId).writeText(inAnalysis.joinToString("\n") { vPosition ->
			val vLines = vPosition.lines.joinToString(";") { "${it.rank},${it.depth},${encode(it.score)},${it.pv.firstOrNull() ?: "-"}" }
			"${vPosition.ply}\t${vPosition.bestMove ?: "-"}\t$vLines"
		})
	}

	/**
	 * Relit l'analyse d'une partie enregistrée par [save].
	 *
	 * @param inId identifiant de la partie.
	 * @return l'analyse, ou null si elle n'est pas enregistrée.
	 */
	private fun load(inId: String): List<PositionAnalysis>? {
		val vFile = cacheFile(inId).takeIf { it.exists() } ?: return null
		return vFile.readLines().map { vLine ->
			val vColumns = vLine.split('\t')
			val vLines = vColumns[2].split(';').map { vText ->
				val vParts = vText.split(',')
				EngineLine(vParts[0].toInt(), vParts[1].toInt(), decode(vParts[2]), if (vParts[3] == "-") emptyList() else listOf(vParts[3]))
			}
			PositionAnalysis(vColumns[0].toInt(), vLines.first().score, vColumns[1].takeIf { it != "-" }, vLines)
		}
	}

	/**
	 * Analyse les parties qui ne sont pas encore en cache (trois moteurs en parallèle).
	 */
	@Test
	fun analyzeGames(): Unit = runBlocking {
		val vCommand = System.getenv("STOCKFISH_CALIBRATION")
		assumeTrue("STOCKFISH_CALIBRATION non défini", !vCommand.isNullOrBlank())
		val vMissing = kFiles.flatMap { samples(it) }.filter { !cacheFile(it.id).exists() }
		val vEngineCount = 3
		vMissing.withIndex().groupBy { it.index % vEngineCount }.values.map { vShare ->
			async(Dispatchers.IO) {
				UciEngine.start(vCommand.trim().split(Regex("\\s+")), mapOf("Threads" to "4", "Hash" to "128")).use { vEngine ->
					vShare.forEach { (_, vSample) -> save(vSample.id, GameAnalyzer(vEngine).analyze(game(vSample)).toList()) }
				}
			}
		}.awaitAll()
	}

	/**
	 * Compare la précision à celle de Chess.com pour plusieurs pentes de la courbe de gain,
	 * sur chaque jeu de parties, à partir des analyses en cache.
	 */
	@Test
	fun fitSlope() {
		val vReport = StringBuilder()
		for (vFile in kFiles) {
			val vGames = samples(vFile).mapNotNull { vSample -> load(vSample.id)?.let { vSample to it } }
			assumeTrue("Analyses absentes : lancer d'abord analyzeGames", vGames.isNotEmpty())
			vReport.append("$vFile (${vGames.size} parties)\n")
			for (vSlope in listOf(0.0015, 0.002, 0.0025, 0.003, 0.0035, WinChances.kLichessSlope, 0.004, 0.005)) {
				val vDiffs = vGames.flatMap { (vSample, vAnalysis) ->
					val (vWhite, vBlack) = Accuracy.ofGame(vAnalysis.map { WinChances.winPercent(it.score, vSlope) })
					listOf(vWhite!! - vSample.whiteAccuracy, vBlack!! - vSample.blackAccuracy)
				}
				vReport.append("  pente %.5f : écart absolu moyen %.2f, écart moyen %+.2f, écart maximal %.1f\n".format(Locale.ROOT, vSlope, vDiffs.map { abs(it) }.average(), vDiffs.average(), vDiffs.maxOf { abs(it) }))
			}
		}
		kLog.writeText(vReport.toString())
		println(vReport)
	}

	/**
	 * Compare plusieurs façons de combiner la précision des coups (moyenne simple, pondérée,
	 * harmonique, méthode de Lichess) pour la pente de Lichess, sur chaque jeu de parties.
	 */
	@Test
	fun compareAggregations() {
		val vReport = StringBuilder()
		for (vFile in kFiles) {
			val vGames = samples(vFile).mapNotNull { vSample -> load(vSample.id)?.let { vSample to it } }
			assumeTrue("Analyses absentes : lancer d'abord analyzeGames", vGames.isNotEmpty())
			vReport.append("$vFile (${vGames.size} parties)\n")
			val vMethods = mapOf<String, (List<Double>) -> Double>(
				"moyenne simple" to { it.average() },
				"moyenne harmonique" to { vValues -> vValues.size / vValues.sumOf { 1 / it.coerceAtLeast(1.0) } },
				"moyenne géométrique" to { vValues -> kotlin.math.exp(vValues.sumOf { kotlin.math.ln(it.coerceAtLeast(1.0)) } / vValues.size) },
			)
			for ((vName, vMethod) in vMethods) {
				val vDiffs = vGames.flatMap { (vSample, vAnalysis) ->
					val vPercents = vAnalysis.map { WinChances.winPercent(it.score) }
					// Précision de chaque coup, du point de vue de son auteur (les blancs jouent les demi-coups pairs).
					val vMoves = (0 until vPercents.size - 1).map { vIndex ->
						if (vIndex % 2 == 0) Accuracy.ofMove(vPercents[vIndex], vPercents[vIndex + 1]) else Accuracy.ofMove(100 - vPercents[vIndex], 100 - vPercents[vIndex + 1])
					}
					val vWhite = vMethod(vMoves.filterIndexed { vIndex, _ -> vIndex % 2 == 0 })
					val vBlack = vMethod(vMoves.filterIndexed { vIndex, _ -> vIndex % 2 == 1 })
					listOf(vWhite - vSample.whiteAccuracy, vBlack - vSample.blackAccuracy)
				}
				vReport.append("  %-20s : écart absolu moyen %.2f, écart moyen %+.2f, écart maximal %.1f\n".format(Locale.ROOT, vName, vDiffs.map { abs(it) }.average(), vDiffs.average(), vDiffs.maxOf { abs(it) }))
			}
		}
		File("build/calibration-aggregations.log").writeText(vReport.toString())
		println(vReport)
	}

	/**
	 * Compare plusieurs planchers de la moyenne harmonique (précision minimale retenue pour un
	 * coup catastrophique), avec la pente de Lichess, sur chaque jeu de parties.
	 */
	@Test
	fun fitHarmonicFloor() {
		val vReport = StringBuilder()
		val vData = kFiles.associateWith { vFile -> samples(vFile).mapNotNull { vSample -> load(vSample.id)?.let { vSample to it } } }
		assumeTrue("Analyses absentes : lancer d'abord analyzeGames", vData.values.all { it.isNotEmpty() })
		for (vFloor in listOf(1.0, 5.0, 10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 40.0, 50.0)) {
			vReport.append("plancher %4.0f :".format(Locale.ROOT, vFloor))
			for ((vFile, vGames) in vData) {
				val vDiffs = vGames.flatMap { (vSample, vAnalysis) ->
					val (vWhite, vBlack) = Accuracy.ofGame(vAnalysis.map { WinChances.winPercent(it.score) }, true, vFloor)
					listOf(vWhite!! - vSample.whiteAccuracy, vBlack!! - vSample.blackAccuracy)
				}
				vReport.append("  %s : écart absolu %.2f, moyen %+.2f, max %.1f".format(Locale.ROOT, vFile.removePrefix("calibration-games").removeSuffix(".tsv").ifEmpty { "-hikaru" }, vDiffs.map { abs(it) }.average(), vDiffs.average(), vDiffs.maxOf { abs(it) }))
			}
			vReport.append("\n")
		}
		File("build/calibration-floor.log").writeText(vReport.toString())
		println(vReport)
	}
}
