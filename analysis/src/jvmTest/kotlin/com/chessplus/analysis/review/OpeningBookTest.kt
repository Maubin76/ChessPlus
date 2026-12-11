package com.chessplus.analysis.review

import com.chessplus.analysis.game.GameReplay
import com.chessplus.core.rules.kStandardFen
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests du livre d'ouvertures, construit à partir des vrais fichiers de Lichess.
 */
class OpeningBookTest {
	companion object {
		/** Livre chargé une seule fois pour tous les tests (fichiers de Lichess, ressources de l'application). */
		val kBook: OpeningBook by lazy {
			OpeningBookLoader.load(listOf("a", "b", "c", "d", "e").map { File("../app/src/main/assets/openings/$it.tsv").reader() })
		}
	}

	/**
	 * Position après une suite de coups.
	 *
	 * @param inMoves coups en notation UCI.
	 * @return la position obtenue.
	 */
	private fun fen(vararg inMoves: String): String = GameReplay.replay(kStandardFen, inMoves.toList()).last().fenAfter

	/**
	 * Toutes les lignes sont chargées, et les ouvertures sont nommées.
	 */
	@Test
	fun namedOpenings() {
		assertTrue(kBook.size > 3000, "Positions : ${kBook.size}")
		assertEquals("B22", kBook.opening(fen("e2e4", "c7c5", "c2c3"))?.eco)
		assertEquals("Sicilian Defense: Alapin Variation", kBook.opening(fen("e2e4", "c7c5", "c2c3"))?.name)
	}

	/**
	 * Une position de la théorie atteinte par un autre ordre de coups est reconnue.
	 */
	@Test
	fun transposition() {
		assertEquals(kBook.opening(fen("d2d4", "g8f6", "c2c4", "e7e6")), kBook.opening(fen("c2c4", "e7e6", "d2d4", "g8f6")))
	}

	/**
	 * Une position hors théorie n'est pas reconnue.
	 */
	@Test
	fun outOfBook() {
		assertTrue(kBook.contains(fen("e2e4")))
		assertFalse(kBook.contains(fen("e2e4", "e7e5", "e1e2", "e8e7", "e2e1", "e7e8", "e1e2")))
		assertNull(kBook.opening(fen("a2a3", "h7h6", "h2h3", "a7a6", "b2b3", "g7g6", "g2g3", "b7b6")))
	}

	/**
	 * Positions légères : celles qui précèdent la dernière position théorique de tête de partie.
	 */
	@Test
	fun lightPositions() {
		// 1. e4 c5 2. c3 : théorie ; 2... a5 : hors théorie (et la suite ne compte plus).
		val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "c7c5", "c2c3", "a7a5", "d2d4"))
		val vGame = com.chessplus.analysis.game.Game(1, "", com.chessplus.analysis.game.Player("A", null, null), com.chessplus.analysis.game.Player("B", null, null), "*", null, null, null, null, kStandardFen, vMoves)
		assertEquals(setOf(0, 1, 2), kBook.lightPositions(vGame))
		val vOffBook = GameReplay.replay(kStandardFen, listOf("a2a3", "h7h6", "h2h3", "a7a6", "b2b3", "g7g6", "g2g3", "b7b6"))
		assertTrue(kBook.lightPositions(vGame.copy(moves = vOffBook)).size < vOffBook.size)
	}
}

