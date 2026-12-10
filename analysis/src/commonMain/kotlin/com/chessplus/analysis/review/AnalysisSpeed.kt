package com.chessplus.analysis.review

/**
 * Vitesse de l'analyse d'une partie : profondeur maximale et durée maximale par position (le moteur
 * s'arrête à la première limite atteinte). Reprise d'AnalyzePlus ; les libellés sont dans l'application.
 *
 * @property depth profondeur maximale.
 * @property maxTimeMs durée maximale par position (millisecondes).
 */
enum class AnalysisSpeed(val depth: Int, val maxTimeMs: Long) {
	/** Rapide : pour un premier coup d'œil (jusqu'à 30 s pour 40 coups). */
	Fast(16, 400L),

	/** Normal : réglage calibré sur la précision de Chess.com (jusqu'à 1 min 20 pour 40 coups). */
	Normal(GameAnalyzer.kDefaultDepth, GameAnalyzer.kDefaultMaxTimeMs),

	/** Approfondi : plus précis dans les positions compliquées (jusqu'à 3 min 20 pour 40 coups). */
	Deep(24, 2500L),
}
