package com.chessplus.analysis.review

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests du classement estimé d'un joueur sur une partie.
 */
class RatingEstimateTest {
	/**
	 * Précision moyenne du niveau : classement inchangé ; au-dessus ou au-dessous, décalé de 25 points par point de précision.
	 */
	@Test
	fun shift() {
		val vExpected = RatingEstimate.expectedAccuracy(1200)
		assertEquals(1200, RatingEstimate.estimate(1200, vExpected))
		assertEquals(1450, RatingEstimate.estimate(1200, vExpected + 10))
		assertEquals(1000, RatingEstimate.estimate(1200, vExpected - 8))
	}

	/**
	 * Décalage plafonné à 600 points, classement jamais sous 100, arrondi à la dizaine.
	 */
	@Test
	fun limits() {
		assertEquals(1800, RatingEstimate.estimate(1200, 100.0))
		assertEquals(100, RatingEstimate.estimate(400, 10.0))
		assertEquals(0, (RatingEstimate.estimate(1503, RatingEstimate.expectedAccuracy(1503)) ?: 1) % 10)
	}

	/**
	 * Sans classement ou sans précision, pas d'estimation.
	 */
	@Test
	fun missing() {
		assertNull(RatingEstimate.estimate(null, 80.0))
		assertNull(RatingEstimate.estimate(1500, null))
	}
}
