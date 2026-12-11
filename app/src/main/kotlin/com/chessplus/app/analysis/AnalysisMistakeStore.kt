package com.chessplus.app.analysis

import com.chessplus.analysis.engine.Engine
import com.chessplus.analysis.engine.EngineException
import com.chessplus.analysis.retry.Retry
import com.chessplus.analysis.retry.RetryItem
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveReview
import com.chessplus.app.AppContainer
import com.chessplus.app.game.MistakeItem
import com.chessplus.app.game.MistakeStore
import com.chessplus.core.model.Move
import com.chessplus.core.model.ThemeSet
import com.chessplus.core.puzzle.Puzzle
import com.chessplus.data.analysis.MistakeRef
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Préfixe de l'identifiant d'un puzzle du mode « Mes erreurs » (« mistake:{partie}:{coup} »). */
private const val kMistakePrefix = "mistake"

/** Profondeur de l'évaluation d'un coup inattendu (celle d'AnalyzePlus). */
private const val kJudgeDepth = 18

/** Durée maximale de cette évaluation (millisecondes). */
private const val kJudgeTimeMs = 800L

/**
 * Retourne l'identifiant du puzzle d'une erreur.
 */
fun mistakePuzzleId(inGameId: Long, inMoveIndex: Int): String = "$kMistakePrefix:$inGameId:$inMoveIndex"

/**
 * Lit l'identifiant d'un puzzle d'erreur : partie et indice du coup, ou null.
 */
fun parseMistakePuzzleId(inId: String): Pair<Long, Int>? {
	val vParts = inId.split(':')
	if (vParts.size != 3 || vParts[0] != kMistakePrefix) return null
	val vGame = vParts[1].toLongOrNull() ?: return null
	val vMove = vParts[2].toIntOrNull() ?: return null
	return vGame to vMove
}

/**
 * Erreurs des parties analysées pour le mode « Mes erreurs » (logique de « Réessayer ses erreurs »
 * d'AnalyzePlus) : chaque erreur devient un puzzle de deux coups, le coup de l'adversaire dans la
 * partie puis le meilleur coup ; un coup inattendu est jugé par Stockfish, lancé à la première
 * demande et arrêté quand l'écran est quitté.
 *
 * @property container dépendances de l'application.
 * @property gameId partie à laquelle se limiter, ou null pour toutes.
 * @property white camp du joueur dans la partie [gameId], ou null (pseudo des réglages).
 */
class AnalysisMistakeStore(private val container: AppContainer, private val gameId: Long?, private val white: Boolean?) : MistakeStore {
	/** Positions rejouées déjà construites, par identifiant de puzzle. */
	private val items = mutableMapOf<String, RetryItem>()

	/** Moteur du juge, lancé à la première demande. */
	private var engine: Engine? = null

	/** Une seule évaluation à la fois, et un seul lancement du moteur. */
	private val engineMutex = Mutex()

	/**
	 * Retourne la prochaine erreur pas encore retrouvée hors de [inServed].
	 */
	override suspend fun next(inServed: Set<String>): MistakeItem? {
		val vRefs = container.analysisRepository().mistakeRefs(container.settingsStore.settings.value.chessComUsername, gameId, white)
		for (vRef in vRefs) {
			if (mistakePuzzleId(vRef.gameId, vRef.moveIndex) in inServed) continue
			build(vRef)?.let { return it }
		}
		return null
	}

	/**
	 * Construit le puzzle d'une erreur, ou retourne null si la position ne peut pas être rejouée.
	 */
	private suspend fun build(inRef: MistakeRef): MistakeItem? {
		val vSaved = container.analysisRepository().load(inRef.gameId) ?: return null
		val vGame = vSaved.game
		val vReview = GameReview(
			vSaved.moveClasses.mapIndexedNotNull { vIndex, vClass -> vClass?.let { MoveReview(vIndex, it, 0.0, 0.0, vSaved.analysis.getOrNull(vIndex)?.bestMove) } },
			vSaved.whiteAccuracy, vSaved.blackAccuracy, emptyList(), null,
		)
		val vItem = Retry.items(vGame, vSaved.analysis, vReview, inRef.white).firstOrNull { it.moveIndex == inRef.moveIndex } ?: return null
		val vPrevious = vGame.moves.getOrNull(inRef.moveIndex - 1) ?: return null
		val vStartFen = if (inRef.moveIndex == 1) vGame.initialFen else vGame.moves[inRef.moveIndex - 2].fenAfter
		val vBest = Move.fromUci(vItem.bestMove)
		val vId = mistakePuzzleId(inRef.gameId, inRef.moveIndex)
		val vPuzzle = Puzzle(
			id = vId,
			fen = vStartFen,
			moves = listOf(Move.fromUci(vPrevious.uci), vBest),
			rating = 0,
			themes = ThemeSet.kEmpty,
			alternatives = vItem.goodMoves.map { Move.fromUci(it) }.toSet() - vBest,
		)
		items[vId] = vItem
		val vMove = vGame.moves[inRef.moveIndex]
		return MistakeItem(vPuzzle, (vMove.ply + 1) / 2, vMove.san, vItem.playedClass)
	}

	/**
	 * Juge un coup inattendu : évaluation de la position obtenue par le moteur (perte d'au plus un coup
	 * « excellent »). Faux si le moteur est absent ou s'arrête.
	 */
	override suspend fun judge(inPuzzleId: String, inMove: Move): Boolean {
		val vItem = items[inPuzzleId] ?: return false
		return engineMutex.withLock {
			try {
				val vEngine = engine ?: container.startEngine().also { engine = it }
				val vScore = vEngine.analyze(vItem.fen, listOf(inMove.toUci()), kJudgeDepth, 1, kJudgeTimeMs).lines.firstOrNull()?.score
				vScore != null && Retry.isGoodEnough(vItem, vScore)
			} catch (_: EngineException) {
				engine?.close()
				engine = null
				false
			}
		}
	}

	/**
	 * Note qu'une erreur a été retrouvée.
	 */
	override suspend fun markSolved(inPuzzleId: String) {
		val (vGame, vMove) = parseMistakePuzzleId(inPuzzleId) ?: return
		container.analysisRepository().markSolved(vGame, vMove, System.currentTimeMillis())
	}

	/**
	 * Arrête le moteur.
	 */
	override fun close() {
		engine?.close()
		engine = null
	}
}
