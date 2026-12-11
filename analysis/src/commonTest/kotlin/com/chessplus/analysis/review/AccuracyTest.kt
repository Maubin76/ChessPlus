package com.chessplus.analysis.review

import com.chessplus.analysis.engine.Score
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests des chances de gain et de la précision.
 */
class AccuracyTest {
	/**
	 * Chances de gain : égalité à 50 %, symétrie, mat au plafond.
	 */
	@Test
	fun winPercent() {
		assertEquals(50.0, WinChances.winPercent(Score.Centipawns(0)), 1e-9)
		assertEquals(100.0, WinChances.winPercent(Score.Centipawns(300)) + WinChances.winPercent(Score.Centipawns(-300)), 1e-9)
		// +3 pions : environ 75 % (modèle de Lichess).
		assertEquals(75.1, WinChances.winPercent(Score.Centipawns(300)), 0.1)
		assertEquals(WinChances.winPercent(Score.Centipawns(1000)), WinChances.winPercent(Score.Mate(2, true)), 1e-9)
		assertEquals(WinChances.winPercent(Score.Centipawns(-5000)), WinChances.winPercent(Score.Mate(0, false)), 1e-9)
	}

	/**
	 * Précision d'un coup : 100 sans perte, environ 64,58 pour 10 points de pourcentage perdus.
	 */
	@Test
	fun moveAccuracy() {
		assertEquals(100.0, Accuracy.ofMove(50.0, 50.0))
		assertEquals(100.0, Accuracy.ofMove(50.0, 60.0))
		assertEquals(64.58, Accuracy.ofMove(60.0, 50.0), 0.01)
		assertEquals(0.0, Accuracy.ofMove(100.0, 0.0))
	}

	/**
	 * Précision de partie : parfaite sans perte, et une gaffe pèse plus qu'une moyenne simple.
	 */
	@Test
	fun gameAccuracy() {
		val (vWhite, vBlack) = Accuracy.ofGame(List(21) { 50.0 })
		assertEquals(100.0, vWhite!!, 1e-9)
		assertEquals(100.0, vBlack!!, 1e-9)
		// Les blancs gaffent à leur 3e coup (de 50 % à 10 %), les noirs jouent parfaitement.
		val vPercents = List(21) { if (it >= 5) 10.0 else 50.0 }
		val (vWhite2, vBlack2) = Accuracy.ofGame(vPercents)
		val vSimpleMean = (9 * 100.0 + Accuracy.ofMove(50.0, 10.0)) / 10
		assertTrue(vWhite2!! < vSimpleMean, "Précision des blancs : $vWhite2")
		assertEquals(100.0, vBlack2!!, 1e-9)
	}
}
