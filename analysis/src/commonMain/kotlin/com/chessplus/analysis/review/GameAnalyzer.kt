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
		val vMoves = inGame.moves.map { it.uci }
		for (vPly in 0..vMoves.size) {
			val vResult = engine.analyze(inGame.initialFen, vMoves.subList(0, vPly), inDepth, inLineCount, inMaxTimeMs)
			val vFen = if (vPly == 0) inGame.initialFen else inGame.moves[vPly - 1].fenAfter
			// Le moteur évalue pour le camp au trait : ramené au point de vue des blancs.
			val vWhiteToMove = vFen.split(' ').getOrNull(1) != "b"
			val vLines = vResult.lines.map { if (vWhiteToMove) it else it.copy(score = it.score.flip()) }
			val vScore = vLines.firstOrNull()?.score ?: throw EngineException("Aucune évaluation pour le demi-coup $vPly")
			emit(PositionAnalysis(vPly, vScore, vResult.bestMove, vLines))
		}
	}
}
