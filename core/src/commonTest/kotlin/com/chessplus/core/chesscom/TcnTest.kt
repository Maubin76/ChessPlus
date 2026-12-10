package com.chessplus.core.chesscom

import com.chessplus.core.model.Move
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Tests du décodage TCN (la partie réelle de 190 demi-coups est rejouée dans les tests de :analysis).
 */
class TcnTest {
	/**
	 * Coups simples : 1. e4 c5 2. c3.
	 */
	@Test
	fun simpleMoves() {
		assertEquals(Move.listFromUci("e2e4 c7c5 c2c3"), Tcn.decode("mCYIks"))
	}

	/**
	 * Promotions : poussée, prise à gauche et prise à droite, pour chaque couleur et chaque pièce.
	 */
	@Test
	fun promotions() {
		// Blancs : e7 (52, « 0 ») ; « { » = dame prise à gauche, « ~ » = dame poussée, « } » = dame prise à droite.
		assertEquals(Move.listFromUci("e7d8q e7e8q e7f8q"), Tcn.decode("0{0~0}"))
		// Noirs : e2 (12) ; « ^ » = cavalier poussé (68 = 64 + 3 + 1), « [ » = tour prise à gauche.
		assertEquals(Move.listFromUci("e2e1n e2d1r"), Tcn.decode("m^m["))
	}

	/**
	 * Une chaîne invalide est refusée.
	 */
	@Test
	fun invalid() {
		assertFailsWith<IllegalArgumentException> { Tcn.decode("abc") }
		assertFailsWith<IllegalArgumentException> { Tcn.decode("m ") }
	}
}
