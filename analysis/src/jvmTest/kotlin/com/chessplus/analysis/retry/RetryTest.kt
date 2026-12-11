package com.chessplus.analysis.retry

import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.MoveReview
import com.chessplus.analysis.review.PositionAnalysis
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
 * Tests de « Réessayer ses erreurs » : choix des positions, camp du joueur, validation (les coups, la session et la sauvegarde passent par ChessPlus aux étapes 3 et 5).
 */
class RetryTest {
	/** Partie : 1. e4 e5 2. Cf3 f6 (erreur des noirs) 3. Cc3 (occasion manquée des blancs) Fc5. */
	private val game = Game(
		1, "", Player("Blanc", null, null), Player("Noir", null, null), "*", null, null, null, null, kStandardFen,
		GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "g1f3", "f7f6", "b1c3", "f8c5")),
	)

	/**
	 * Analyse d'une position : lignes (premier coup, évaluation des blancs).
	 *
	 * @param inPly demi-coups joués.
	 * @param inLines lignes du moteur.
	 * @return l'analyse.
	 */
	private fun position(inPly: Int, vararg inLines: Pair<String, Int>): PositionAnalysis {
		val vLines = inLines.mapIndexed { vIndex, (vMove, vCp) -> EngineLine(vIndex + 1, 18, Score.Centipawns(vCp), listOf(vMove)) }
		return PositionAnalysis(inPly, vLines.first().score, vLines.first().pv.first(), vLines)
	}

	/** Analyse : après 2...f6, les blancs gagnent avec Cxe5 ; la deuxième ligne d4 est presque aussi bonne. */
	private val analysis = listOf(
		position(0, "e2e4" to 30),
		position(1, "e7e5" to 30),
		position(2, "g1f3" to 30),
		position(3, "b8c6" to 30, "d7d6" to 40),
		position(4, "f3e5" to 300, "d2d4" to 290),
		position(5, "f8c5" to 40),
		position(6, "e1g1" to 40),
	)

	/** Bilan : 2...f6 erreur, 3. Cc3 occasion manquée. */
	private val review = GameReview(
		listOf(
			MoveReview(0, MoveClass.Book, 0.0, 100.0, "e2e4"),
			MoveReview(1, MoveClass.Book, 0.0, 100.0, "e7e5"),
			MoveReview(2, MoveClass.Best, 0.0, 100.0, "g1f3"),
			MoveReview(3, MoveClass.Mistake, 0.15, 50.0, "b8c6"),
			MoveReview(4, MoveClass.Miss, 0.2, 40.0, "f3e5"),
			MoveReview(5, MoveClass.Best, 0.0, 100.0, "f8c5"),
		),
		90.0, 80.0, emptyList(), null,
	)

	/**
	 * Seules les erreurs du camp choisi sont retenues, avec leur position et leurs bons coups.
	 */
	@Test
	fun items() {
		val vWhite = Retry.items(game, analysis, review, true)
		assertEquals(listOf(4), vWhite.map { it.moveIndex })
		val vItem = vWhite.single()
		assertEquals(game.moves[3].fenAfter, vItem.fen)
		assertEquals("Nc3", vItem.playedSan)
		assertEquals("f3e5", vItem.bestMove)
		assertEquals(setOf("f3e5", "d2d4"), vItem.goodMoves)
		assertEquals(listOf(3), Retry.items(game, analysis, review, false).map { it.moveIndex })
	}

	/**
	 * Camp du joueur : celui de son pseudo, sinon celui vu en bas de l'échiquier.
	 */
	@Test
	fun userSide() {
		assertTrue(Retry.userWhite(game, "blanc", true))
		assertFalse(Retry.userWhite(game, " Noir ", false))
		assertTrue(Retry.userWhite(game, "", false))
		assertFalse(Retry.userWhite(game, "Autre", true))
	}

	/**
	 * Validation d'un coup hors des lignes du moteur, d'après l'évaluation de la position obtenue.
	 */
	@Test
	fun goodEnough() {
		val vItem = Retry.items(game, analysis, review, true).single()
		// Évaluation du point de vue des noirs (au trait) : -2,95 pour eux, presque le meilleur.
		assertTrue(Retry.isGoodEnough(vItem, Score.Centipawns(-295)))
		assertFalse(Retry.isGoodEnough(vItem, Score.Centipawns(-40)))
	}
}
