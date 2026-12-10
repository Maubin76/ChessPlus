package com.chessplus.analysis.review

import com.chessplus.analysis.game.GameReplay
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests de la détection des sacrifices et des reprises.
 */
class MaterialTest {
	/**
	 * Vérifie si le dernier coup d'une suite est un sacrifice.
	 *
	 * @param inMoves coups en notation UCI.
	 * @return vrai si le dernier coup sacrifie du matériel.
	 */
	private fun sacrifice(vararg inMoves: String): Boolean {
		val vMoves = GameReplay.replay(kStandardFen, inMoves.toList())
		val vBefore = if (vMoves.size >= 2) vMoves[vMoves.size - 2].fenAfter else kStandardFen
		return ChesslibMaterial.isSacrifice(vBefore, vMoves.last().uci, vMoves.last().fenAfter)
	}

	/**
	 * Fou pris par le roi en f7 sans reprise : sacrifice.
	 */
	@Test
	fun bishopSacrifice() {
		assertTrue(sacrifice("e2e4", "e7e5", "f1c4", "b8c6", "c4f7"))
	}

	/**
	 * Échange de dames et coup tranquille : pas de sacrifice.
	 */
	@Test
	fun notSacrifice() {
		// Échange de dames (le test d'AnalyzePlus jouait d5d1, illégal, que chesslib acceptait).
		assertFalse(sacrifice("e2e4", "d7d5", "e4d5", "d8d5", "d1f3", "d5f3"))
		assertFalse(sacrifice("e2e4", "e7e5", "g1f3"))
		// Pion laissé en prise : trop peu pour parler de sacrifice.
		assertFalse(sacrifice("e2e4", "d7d5"))
	}

	/**
	 * Cavalier attaqué seulement par un pion cloué : pas de sacrifice ; même coup sans clouage : sacrifice.
	 */
	@Test
	fun pinnedAttacker() {
		val vPinned = GameReplay.replay("6k1/6p1/8/8/4N3/8/8/6RK w - - 0 1", listOf("e4f6")).last()
		assertFalse(ChesslibMaterial.isSacrifice("6k1/6p1/8/8/4N3/8/8/6RK w - - 0 1", "e4f6", vPinned.fenAfter))
		val vFree = GameReplay.replay("6k1/6p1/8/8/4N3/8/8/7K w - - 0 1", listOf("e4f6")).last()
		assertTrue(ChesslibMaterial.isSacrifice("6k1/6p1/8/8/4N3/8/8/7K w - - 0 1", "e4f6", vFree.fenAfter))
	}

	/**
	 * Reprise sur la case de la prise adverse.
	 */
	@Test
	fun recapture() {
		val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "d7d5", "e4d5", "d8d5"))
		assertTrue(ChesslibMaterial.isRecapture("e4d5", vMoves[1].fenAfter, "d8d5"))
		assertFalse(ChesslibMaterial.isRecapture("d7d5", vMoves[0].fenAfter, "e4d5"))
	}
}
