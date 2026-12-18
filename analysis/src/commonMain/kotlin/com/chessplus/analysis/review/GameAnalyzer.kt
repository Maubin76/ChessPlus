package com.chessplus.analysis.review

import com.chessplus.analysis.engine.Engine
import com.chessplus.analysis.engine.EngineException
import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Analyse d'une position de la partie.
 *
 * @property ply nombre de demi-coups joués avant cette position (0 : position de départ).
 * @property score évaluation, du point de vue des blancs.
 * @property bestMove meilleur coup en notation UCI, ou null si la partie est finie.
 * @property lines lignes de jeu proposées, évaluations du point de vue des blancs.
 */
data class PositionAnalysis(val ply: Int, val score: Score, val bestMove: String?, val lines: List<EngineLine>)

/**
 * Analyse toutes les positions d'une partie avec un moteur.
 *
 * @property engine moteur utilisé.
 */
class GameAnalyzer(private val engine: Engine) {
	companion object {
		/** Profondeur maximale par défaut. */
		const val kDefaultDepth = 20

		/**
		 * Durée maximale par position (millisecondes) : en milieu de partie compliqué, la profondeur
		 * maximale demanderait plusieurs secondes. Une partie de 50 coups s'analyse en 1 min 30 environ.
		 */
		const val kDefaultMaxTimeMs = 1000L

		/** Lignes par position : la meilleure et la suivante, pour repérer les coups uniques. */
		const val kDefaultLineCount = 2

		/** Profondeur de la passe rapide de l'analyse en deux passes. */
		const val kQuickDepth = 12

		/** Durée maximale par position de la passe rapide (millisecondes). */
		const val kQuickMaxTimeMs = 200L
	}

	/**
	 * Analyse la position de départ puis la position après chaque coup, dans l'ordre.
	 *
	 * @param inGame partie à analyser.
	 * @param inDepth profondeur d'analyse maximale.
	 * @param inLineCount nombre de lignes de jeu par position.
	 * @param inMaxTimeMs durée maximale par position (millisecondes), ou null sans limite de temps.
	 * @return les analyses, émises au fur et à mesure (nombre de coups + 1 au total).
	 */
	fun analyze(inGame: Game, inDepth: Int = kDefaultDepth, inLineCount: Int = kDefaultLineCount, inMaxTimeMs: Long? = kDefaultMaxTimeMs): Flow<PositionAnalysis> = flow {
		engine.newGame()
		for (vPly in 0..inGame.moves.size) {
			emit(analyzePosition(inGame, vPly, inDepth, inLineCount, inMaxTimeMs))
		}
	}

	/**
	 * Analyse en deux passes, pour montrer vite un bilan provisoire : une passe rapide sur toutes les
	 * positions ([kQuickDepth], au plus [kQuickMaxTimeMs] par position), puis une passe normale qui
	 * affine chaque position, sauf celles de [inSkipRefine] (positions de la théorie, dont l'analyse
	 * rapide suffit). La mémoire du moteur est gardée d'une passe à l'autre.
	 *
	 * @param inGame partie à analyser.
	 * @param inDepth profondeur maximale de la passe normale.
	 * @param inMaxTimeMs durée maximale par position de la passe normale (millisecondes), ou null.
	 * @param inSkipRefine positions (nombre de demi-coups joués) que la passe normale n'analyse pas ;
	 *   lu au début de la passe normale (le livre d'ouvertures peut se charger pendant la passe rapide).
	 * @param inLineCount nombre de lignes de jeu par position.
	 * @param inBeforePosition appelé avant chaque position (par exemple pour changer la puissance du moteur).
	 * @return les analyses, émises au fur et à mesure : d'abord une par position (passe rapide), puis
	 *   celles qui remplacent les analyses rapides (passe normale).
	 */
	fun analyzeInTwoPasses(
		inGame: Game,
		inDepth: Int,
		inMaxTimeMs: Long?,
		inSkipRefine: suspend () -> Set<Int>,
		inLineCount: Int = kDefaultLineCount,
		inBeforePosition: suspend () -> Unit = {},
	): Flow<AnalysisUpdate> = flow {
		engine.newGame()
		for (vPly in 0..inGame.moves.size) {
			inBeforePosition()
			emit(AnalysisUpdate(AnalysisPass.Quick, analyzePosition(inGame, vPly, kQuickDepth, inLineCount, kQuickMaxTimeMs)))
		}
		val vSkip = inSkipRefine()
		for (vPly in 0..inGame.moves.size) {
			if (vPly !in vSkip) {
				inBeforePosition()
				emit(AnalysisUpdate(AnalysisPass.Refine, analyzePosition(inGame, vPly, inDepth, inLineCount, inMaxTimeMs)))
			}
		}
	}

	/**
	 * Analyse la position obtenue après [inPly] demi-coups ; évaluations ramenées au point de vue des
	 * blancs (aussi utilisée pour les variantes explorées sur l'écran d'analyse).
	 *
	 * @throws EngineException si le moteur ne donne aucune évaluation.
	 */
	suspend fun analyzePosition(inGame: Game, inPly: Int, inDepth: Int, inLineCount: Int, inMaxTimeMs: Long?): PositionAnalysis {
		val vMoves = inGame.moves.subList(0, inPly).map { it.uci }
		val vResult = engine.analyze(inGame.initialFen, vMoves, inDepth, inLineCount, inMaxTimeMs)
		val vFen = if (inPly == 0) inGame.initialFen else inGame.moves[inPly - 1].fenAfter
		// Le moteur évalue pour le camp au trait : ramené au point de vue des blancs.
		val vWhiteToMove = vFen.split(' ').getOrNull(1) != "b"
		val vLines = vResult.lines.map { if (vWhiteToMove) it else it.copy(score = it.score.flip()) }
		val vScore = vLines.firstOrNull()?.score ?: throw EngineException("Aucune évaluation pour le demi-coup $inPly")
		return PositionAnalysis(inPly, vScore, vResult.bestMove, vLines)
	}
}

/**
 * Passe d'une analyse en deux temps.
 */
enum class AnalysisPass {
	/** Passe rapide : bilan provisoire. */
	Quick,

	/** Passe normale : analyse définitive d'une position. */
	Refine,
}

/**
 * Analyse d'une position émise par [GameAnalyzer.analyzeInTwoPasses].
 *
 * @property pass passe qui l'a produite.
 * @property position analyse de la position.
 */
data class AnalysisUpdate(val pass: AnalysisPass, val position: PositionAnalysis)
