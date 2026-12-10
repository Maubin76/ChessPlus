package com.chessplus.analysis.review

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests de la classification des coups, avec des analyses écrites à la main.
 */
class GameReviewerTest {
	/**
	 * Analyse d'une position.
	 *
	 * @param inPly demi-coups joués.
	 * @param inLines lignes (premier coup, évaluation des blancs en centièmes de pion), de la meilleure à la moins bonne.
	 * @return l'analyse.
	 */
	private fun position(inPly: Int, vararg inLines: Pair<String, Int>): PositionAnalysis {
		val vLines = inLines.mapIndexed { vIndex, (vMove, vCp) -> EngineLine(vIndex + 1, 18, Score.Centipawns(vCp), listOf(vMove)) }
		return PositionAnalysis(inPly, vLines.first().score, vLines.first().pv.first(), vLines)
	}

	/**
	 * Partie à partir de coups UCI.
	 *
	 * @param inStartFen position de départ.
	 * @param inMoves coups.
	 * @return la partie.
	 */
	private fun game(inStartFen: String, vararg inMoves: String): Game =
		Game(1, "", Player("W", null, null), Player("B", null, null), "*", null, null, null, null, inStartFen, GameReplay.replay(inStartFen, inMoves.toList()))

	/**
	 * Seuils de points attendus perdus : meilleur, excellent, bon, imprécision, erreur, gaffe.
	 */
	@Test
	fun thresholds() {
		val vGame = game(kStandardFen, "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "d7d6")
		// Évaluations des blancs : chaque coup des noirs est meilleur ou pire selon le décalage choisi.
		val vAnalysis = listOf(
			position(0, "e2e4" to 30, "d2d4" to 25),
			position(1, "e7e5" to 30, "c7c5" to 35),
			position(2, "g1f3" to 30, "b1c3" to 20),
			position(3, "b8c6" to 30, "g8f6" to 35),
			position(4, "f1b5" to 30, "f1c4" to 25),
			position(5, "g8f6" to 30, "f8c5" to 40),
			// Après 3...d6 : +3,00 pour les blancs, une gaffe des noirs.
			position(6, "c4f7" to 300, "d2d4" to 280),
		)
		val vReview = GameReviewer(null).review(vGame, vAnalysis)
		assertEquals(
			listOf(MoveClass.Best, MoveClass.Best, MoveClass.Best, MoveClass.Best, MoveClass.Excellent, MoveClass.Blunder),
			vReview.moves.map { it.moveClass },
		)
		assertTrue(vReview.moves[5].expectedPointsLost > 0.20)
		assertEquals("g8f6", vReview.moves[5].bestMove)
	}

	/**
	 * Théorie : les coups connus sont « théoriques », puis plus rien une fois sorti du livre.
	 */
	@Test
	fun book() {
		val vGame = game(kStandardFen, "e2e4", "c7c5", "a2a3", "e7e5")
		val vAnalysis = listOf(
			position(0, "e2e4" to 30),
			position(1, "c7c5" to 30),
			position(2, "g1f3" to 30),
			position(3, "b8c6" to 20),
			position(4, "g1f3" to 30),
		)
		val vReview = GameReviewer(OpeningBookTest.kBook).review(vGame, vAnalysis)
		assertEquals(MoveClass.Book, vReview.moves[0].moveClass)
		assertEquals(MoveClass.Book, vReview.moves[1].moveClass)
		// 2. a3 est dans la théorie (sicilienne, variante Mengarini), 2...e5 non.
		assertFalse(vReview.moves[3].moveClass == MoveClass.Book)
		assertEquals(MoveClass.Book, vReview.moves[2].moveClass)
		assertEquals("Sicilian Defense: Mengarini Variation", vReview.opening?.name)
	}

	/**
	 * Seul bon coup : très bon ; même coup si c'est une simple reprise : meilleur.
	 */
	@Test
	fun great() {
		val vGame = game(kStandardFen, "e2e4", "d7d5", "e4d5", "d8d5")
		val vAnalysis = listOf(
			position(0, "e2e4" to 30),
			position(1, "d7d5" to 30, "e7e5" to 20),
			position(2, "e4d5" to 30, "b1c3" to 20),
			// Reprise de la dame sur d5 : seul bon coup, mais évident.
			position(3, "d8d5" to 30, "g8f6" to 400),
			position(4, "b1c3" to 30),
		)
		val vReview = GameReviewer(null).review(vGame, vAnalysis)
		assertEquals(MoveClass.Best, vReview.moves[3].moveClass)

		val vAnalysis2 = vAnalysis.toMutableList()
		// 2. exd5 seul bon coup (l'autre ligne perd) : très bon.
		vAnalysis2[2] = position(2, "e4d5" to 30, "b1c3" to -400)
		assertEquals(MoveClass.Great, GameReviewer(null).review(vGame, vAnalysis2).moves[2].moveClass)
	}

	/**
	 * Sacrifice correct dans une position non gagnée : brillant.
	 */
	@Test
	fun brilliant() {
		// 1. e4 e5 2. Bc4 Nc6 3. Bxf7+ : le fou peut être pris par le roi sans reprise.
		val vGame = game(kStandardFen, "e2e4", "e7e5", "f1c4", "b8c6", "c4f7")
		val vAnalysis = listOf(
			position(0, "e2e4" to 30),
			position(1, "e7e5" to 30),
			position(2, "f1c4" to 30),
			position(3, "b8c6" to 30),
			position(4, "c4f7" to 60, "g1f3" to 30),
			position(5, "e8f7" to 60),
		)
		assertEquals(MoveClass.Brilliant, GameReviewer(null).review(vGame, vAnalysis).moves[4].moveClass)
	}

	/**
	 * Occasion manquée : l'adversaire gaffe, le joueur ne l'exploite pas mais ne se met pas en danger.
	 */
	@Test
	fun miss() {
		val vGame = game(kStandardFen, "e2e4", "e7e5", "g1f3", "f7f6", "b1c3")
		val vAnalysis = listOf(
			position(0, "e2e4" to 30),
			position(1, "e7e5" to 30),
			position(2, "g1f3" to 30),
			position(3, "b8c6" to 30),
			// Après 2...f6 : les blancs peuvent gagner avec Nxe5 (+3,00).
			position(4, "f3e5" to 300, "b1c3" to 40),
			position(5, "f8c5" to 40),
		)
		val vReview = GameReviewer(null).review(vGame, vAnalysis)
		assertEquals(MoveClass.Blunder, vReview.moves[3].moveClass)
		assertEquals(MoveClass.Miss, vReview.moves[4].moveClass)
	}
}
