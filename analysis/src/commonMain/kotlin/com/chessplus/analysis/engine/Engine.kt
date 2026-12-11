package com.chessplus.analysis.engine

/**
 * Évaluation d'une position par le moteur, du point de vue d'un camp.
 */
sealed interface Score {
	/**
	 * Avantage en centièmes de pion.
	 *
	 * @property value avantage (positif : le camp considéré est mieux).
	 */
	data class Centipawns(val value: Int) : Score

	/**
	 * Mat forcé.
	 *
	 * @property moves nombre de coups avant le mat (0 : le camp au trait est déjà mat).
	 * @property winning vrai si le camp considéré donne le mat, faux s'il le subit.
	 */
	data class Mate(val moves: Int, val winning: Boolean) : Score

	/**
	 * Même évaluation, vue par l'autre camp.
	 *
	 * @return l'évaluation inversée.
	 */
	fun flip(): Score = when (this) {
		is Centipawns -> Centipawns(-value)
		is Mate -> Mate(moves, !winning)
	}
}

/**
 * Ligne de jeu proposée par le moteur.
 *
 * @property rank rang de la ligne (1 : meilleure).
 * @property depth profondeur atteinte.
 * @property score évaluation, du point de vue du camp au trait.
 * @property pv suite de coups prévue, en notation UCI.
 */
data class EngineLine(val rank: Int, val depth: Int, val score: Score, val pv: List<String>)

/**
 * Résultat de l'analyse d'une position.
 *
 * @property lines lignes de jeu, de la meilleure à la moins bonne.
 * @property bestMove meilleur coup en notation UCI, ou null si la partie est finie (mat, pat).
 */
data class EngineResult(val lines: List<EngineLine>, val bestMove: String?)

/**
 * Erreur du moteur, avec un message affichable.
 */
class EngineException(inMessage: String, inCause: Throwable? = null) : Exception(inMessage, inCause)

/**
 * Moteur d'analyse d'échecs.
 */
interface Engine : AutoCloseable {
	/**
	 * Prévient le moteur qu'une nouvelle partie commence (vide sa mémoire de positions).
	 */
	suspend fun newGame()

	/**
	 * Analyse la position obtenue après une suite de coups. L'historique permet au moteur de
	 * reconnaître les répétitions de position.
	 *
	 * @param inStartFen position de départ.
	 * @param inMoves coups joués depuis la position de départ, en notation UCI.
	 * @param inDepth profondeur d'analyse maximale.
	 * @param inLineCount nombre de lignes de jeu demandées.
	 * @param inMaxTimeMs durée maximale de l'analyse (millisecondes), ou null pour atteindre la profondeur demandée.
	 * @return le résultat de l'analyse.
	 * @throws EngineException si le moteur ne répond plus.
	 */
	suspend fun analyze(inStartFen: String, inMoves: List<String>, inDepth: Int, inLineCount: Int, inMaxTimeMs: Long? = null): EngineResult

	/**
	 * Change le nombre de fils de calcul entre deux analyses (sans effet par défaut).
	 *
	 * @param inThreads nombre de fils.
	 * @throws EngineException si le moteur ne répond plus.
	 */
	suspend fun setThreads(inThreads: Int) = Unit
}
