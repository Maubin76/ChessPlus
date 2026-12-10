package com.chessplus.analysis.game

import com.chessplus.core.chesscom.Tcn
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * Tests du rejeu des coups par les règles de `:core`.
 */
class GameReplayTest {
	/**
	 * Partie réelle (Chess.com 189134040280, 190 demi-coups avec promotions) : la position finale
	 * correspond à celle donnée par l'API officielle.
	 */
	@Test
	fun realGame() {
		val vTcn = javaClass.getResource("/game-189134040280.tcn")!!.readText()
		val vMoves = GameReplay.replay(kStandardFen, Tcn.decode(vTcn).map { it.toUci() })
		assertEquals(190, vMoves.size)
		assertEquals("e4", vMoves.first().san)
		assertEquals("8/8/8/K7/8/2P1q2Q/3kq3/8 w - - 6 96", vMoves.last().fenAfter)
		assertFailsWith<IllegalArgumentException> { GameReplay.replay(kStandardFen, listOf("e2e5")) }
	}

	/**
	 * Conversion d'une suite UCI en notation algébrique, arrêtée au premier coup illégal.
	 */
	@Test
	fun sanLine() {
		assertEquals(listOf("e4", "e5", "Nf3"), GameReplay.sanLine(kStandardFen, listOf("e2e4", "e7e5", "g1f3")))
		assertEquals(listOf("e4"), GameReplay.sanLine(kStandardFen, listOf("e2e4", "e2e4")))
		assertEquals(listOf("e4", "e5"), GameReplay.sanLine(kStandardFen, listOf("e2e4", "e7e5", "g1f3"), 2))
	}
}
