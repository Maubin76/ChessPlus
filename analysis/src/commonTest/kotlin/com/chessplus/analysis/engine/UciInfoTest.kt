package com.chessplus.analysis.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests de la lecture des lignes « info » (lignes réelles de Stockfish 19).
 */
class UciInfoTest {
	/**
	 * Évaluation en centièmes de pion, avec rang et suite de coups.
	 */
	@Test
	fun centipawns() {
		val vInfo = UciInfo.parse("info depth 12 seldepth 18 multipv 2 score cp -32 nodes 58491 nps 33366 hashfull 20 tbhits 0 time 1753 pv c7c5 g1f3 b8c6")
		assertEquals(UciInfo(12, 2, Score.Centipawns(-32), false, listOf("c7c5", "g1f3", "b8c6")), vInfo)
	}

	/**
	 * Mat donné, mat subi et position déjà mat (sans suite de coups).
	 */
	@Test
	fun mate() {
		assertEquals(Score.Mate(3, true), UciInfo.parse("info depth 20 multipv 1 score mate 3 pv d1h5")?.score)
		assertEquals(Score.Mate(2, false), UciInfo.parse("info depth 20 multipv 1 score mate -2 pv g8h8")?.score)
		assertEquals(UciInfo(0, 1, Score.Mate(0, false), false, emptyList()), UciInfo.parse("info depth 0 score mate 0"))
	}

	/**
	 * Borne provisoire et champ « wdl » (trois valeurs).
	 */
	@Test
	fun boundAndWdl() {
		val vInfo = UciInfo.parse("info depth 15 seldepth 20 multipv 1 score cp 40 lowerbound wdl 98 880 22 nodes 1000 pv e2e4")
		assertTrue(vInfo!!.bound)
		assertEquals(Score.Centipawns(40), vInfo.score)
		assertEquals(listOf("e2e4"), vInfo.pv)
	}

	/**
	 * Lignes sans évaluation ignorées.
	 */
	@Test
	fun ignored() {
		assertNull(UciInfo.parse("info string NNUE evaluation using nn-1c0000000000.nnue enabled"))
		assertNull(UciInfo.parse("info depth 10 currmove e2e4 currmovenumber 1"))
		assertNull(UciInfo.parse("bestmove e7e5 ponder g1f3"))
	}
}
