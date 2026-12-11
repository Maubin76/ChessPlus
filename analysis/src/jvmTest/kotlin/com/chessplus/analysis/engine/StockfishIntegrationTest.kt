package com.chessplus.analysis.engine

import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.GameAnalyzer
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.OpeningBookTest
import com.chessplus.core.chesscom.Tcn
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/**
 * Test avec le vrai Stockfish, lancé par la commande de la variable d'environnement
 * STOCKFISH_COMMAND (par exemple le binaire Android sous émulation ARM dans Docker).
 * Ignoré si la variable n'est pas définie.
 */
class StockfishIntegrationTest {
	/**
	 * Lance le moteur décrit par STOCKFISH_COMMAND.
	 *
	 * @return le moteur prêt à analyser.
	 */
	private suspend fun start(): UciEngine {
		val vCommand = System.getenv("STOCKFISH_COMMAND")
		assumeTrue("STOCKFISH_COMMAND non défini", !vCommand.isNullOrBlank())
		return UciEngine.start(vCommand.trim().split(Regex("\\s+")), mapOf("Threads" to "2", "Hash" to "32"))
	}

	/**
	 * Début d'une partie réelle analysé à faible profondeur : une évaluation et un meilleur coup par position.
	 */
	@Test
	fun analyzeRealGame() = runBlocking {
		start().use { vEngine ->
			val vTcn = javaClass.getResource("/game-189134040280.tcn")!!.readText()
			val vGame = Game(189134040280, "", Player("W", null, null), Player("B", null, null), "0-1", null, null, null, null, kStandardFen, GameReplay.replay(kStandardFen, Tcn.decode(vTcn).map { it.toUci() }))
			val vAnalysis = GameAnalyzer(vEngine).analyze(vGame, 8, 2).take(12).toList()
			assertEquals((0..11).toList(), vAnalysis.map { it.ply })
			assertTrue(vAnalysis.all { it.bestMove != null && it.lines.size == 2 && it.lines[0].depth == 8 })
			// Position de départ : légère avance des blancs.
			val vStart = vAnalysis[0].score as Score.Centipawns
			assertTrue(vStart.value in 0..80, "Évaluation de départ inattendue : ${vStart.value}")
		}
	}

	/**
	 * Mat du berger : la position finale est évaluée « mat 0 » au détriment des noirs, sans meilleur coup.
	 */
	@Test
	fun checkmate() = runBlocking {
		start().use { vEngine ->
			val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7"))
			val vGame = Game(1, "", Player("W", null, null), Player("B", null, null), "1-0", null, null, null, null, kStandardFen, vMoves)
			val vLast = GameAnalyzer(vEngine).analyze(vGame, 8, 2).toList().last()
			assertNull(vLast.bestMove)
			assertEquals(Score.Mate(0, true), vLast.score)
		}
	}

	/**
	 * Bilan complet d'une partie réelle (lent sous émulation) : affiche la précision et les
	 * classifications, pour comparaison avec le bilan de Chess.com. Lancé seulement si
	 * STOCKFISH_REVIEW_DEPTH est défini.
	 */
	@Test
	fun reviewRealGame() = runBlocking {
		val vDepth = System.getenv("STOCKFISH_REVIEW_DEPTH")?.toIntOrNull()
		assumeTrue("STOCKFISH_REVIEW_DEPTH non défini", vDepth != null)
		start().use { vEngine ->
			val vTcn = javaClass.getResource("/game-189134040280.tcn")!!.readText()
			val vGame = Game(189134040280, "", Player("Brave_spirit12", null, null), Player("Hikaru", null, null), "0-1", null, null, null, null, kStandardFen, GameReplay.replay(kStandardFen, Tcn.decode(vTcn).map { it.toUci() }))
			val vAnalysis = GameAnalyzer(vEngine).analyze(vGame, vDepth!!, 2).toList()
			val vReview = GameReviewer(OpeningBookTest.kBook).review(vGame, vAnalysis)
			println("Ouverture : ${vReview.opening}")
			println("Précision : blancs ${vReview.whiteAccuracy}, noirs ${vReview.blackAccuracy}")
			val vWhite = vReview.counts(true, vGame)
			val vBlack = vReview.counts(false, vGame)
			MoveClass.entries.forEach { println("${it.name.padEnd(11)} ${vWhite[it]}\t${vBlack[it]}") }
			vReview.moves.filter { it.moveClass in setOf(MoveClass.Brilliant, MoveClass.Great, MoveClass.Mistake, MoveClass.Miss, MoveClass.Blunder) }.forEach {
				val vMove = vGame.moves[it.moveIndex]
				println("${(vMove.ply + 1) / 2}${if (vMove.isWhite) "." else "..."} ${vMove.san} : ${it.moveClass} (perte ${"%.3f".format(it.expectedPointsLost)}, meilleur ${it.bestMove})")
			}
			assertEquals(vGame.moves.size, vReview.moves.size)
		}
	}
}
