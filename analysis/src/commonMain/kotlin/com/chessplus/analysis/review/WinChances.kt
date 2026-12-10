package com.chessplus.analysis.review

import com.chessplus.analysis.engine.Score
import kotlin.math.exp

/**
 * Conversion d'une évaluation en chances de gain, avec le modèle publié par Lichess (ajusté sur
 * des parties réelles). Chess.com utilise un modèle comparable, non publié, appelé « points attendus ».
 */
object WinChances {
	/** Plafond des centièmes de pion : au-delà, la partie est considérée comme gagnée. Un mat compte pour ce plafond. */
	private const val kCentipawnCeiling = 1000

	/** Pente de la courbe logistique du modèle de Lichess (joueurs forts). */
	const val kLichessSlope = 0.00368208

	/**
	 * Pourcentage de gain d'un camp.
	 *
	 * @param inScore évaluation du point de vue de ce camp.
	 * @param inSlope pente de la courbe : plus elle est faible, moins un avantage garantit le gain.
	 * @return le pourcentage de gain, de 0 à 100 (50 : égalité).
	 */
	fun winPercent(inScore: Score, inSlope: Double = kLichessSlope): Double {
		val vCentipawns = when (inScore) {
			is Score.Centipawns -> inScore.value.coerceIn(-kCentipawnCeiling, kCentipawnCeiling)
			is Score.Mate -> if (inScore.winning) kCentipawnCeiling else -kCentipawnCeiling
		}
		return 50 + 50 * (2 / (1 + exp(-inSlope * vCentipawns)) - 1)
	}

	/**
	 * Points attendus d'un camp (1 : gain, 0,5 : nulle, 0 : perte).
	 *
	 * @param inScore évaluation du point de vue de ce camp.
	 * @return les points attendus, de 0 à 1.
	 */
	fun expectedPoints(inScore: Score): Double = winPercent(inScore) / 100
}
