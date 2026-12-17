package com.chessplus.analysis.review

import kotlin.math.roundToInt

/**
 * Classement estimé d'un joueur sur une partie, ancré sur son classement Chess.com : le classement
 * est décalé selon l'écart entre sa précision et la précision moyenne des joueurs de ce niveau.
 *
 * Calibrage sur les 100 parties de joueur des fichiers de calibrage (`jvmTest/resources`) : la
 * précision moyenne vaut environ 66,8 + 0,0058 × classement (70 vers 600, 74 vers 1 200, 84 vers
 * 3 000), avec un écart type de 11,5 points d'une partie à l'autre. La précision seule est trop
 * bruitée pour donner un classement (± 1 000 points) : chaque point d'écart ne décale le classement
 * que de [kPointsPerAccuracy] points, et le décalage est plafonné à [kMaxShift] (une partie ne
 * renseigne que modérément sur le niveau).
 */
object RatingEstimate {
	/** Précision moyenne d'un joueur classé 0 (ordonnée à l'origine du calibrage). */
	private const val kExpectedBase = 66.79

	/** Gain de précision moyenne par point de classement. */
	private const val kExpectedPerRating = 0.0058

	/** Décalage du classement par point de précision au-dessus ou au-dessous de la moyenne. */
	const val kPointsPerAccuracy = 25

	/** Décalage maximal du classement, dans un sens ou dans l'autre. */
	const val kMaxShift = 600

	/** Classement estimé minimal. */
	private const val kMinRating = 100

	/** Arrondi du classement estimé (dizaines). */
	private const val kRounding = 10

	/**
	 * Retourne la précision moyenne des joueurs d'un classement donné.
	 */
	fun expectedAccuracy(inRating: Int): Double = kExpectedBase + kExpectedPerRating * inRating

	/**
	 * Retourne le classement estimé d'un joueur classé [inRating] qui a joué une partie avec la
	 * précision [inAccuracy], arrondi à la dizaine, ou null sans classement ou sans précision.
	 */
	fun estimate(inRating: Int?, inAccuracy: Double?): Int? {
		if (inRating == null || inAccuracy == null) return null
		val vShift = ((inAccuracy - expectedAccuracy(inRating)) * kPointsPerAccuracy).coerceIn(-kMaxShift.toDouble(), kMaxShift.toDouble())
		val vEstimate = ((inRating + vShift) / kRounding).roundToInt() * kRounding
		return vEstimate.coerceAtLeast(kMinRating)
	}
}
