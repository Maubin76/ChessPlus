package com.chessplus.analysis.review

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests des commentaires de coups et de la numérotation des suites (repris de NotationTest d'AnalyzePlus).
 */
class MoveCommentsTest {
	/**
	 * Numérotation des suites, depuis les blancs ou les noirs.
	 */
	@Test
	fun numberedLine() {
		assertEquals("1. e4 e5 2. Nf3", MoveComments.numbered(kStandardFen, listOf("e4", "e5", "Nf3")))
		val vAfterE4 = GameReplay.replay(kStandardFen, listOf("e2e4")).last().fenAfter
		assertEquals("1… e5 2. Nf3", MoveComments.numbered(vAfterE4, listOf("e5", "Nf3")))
	}

	/**
	 * Commentaire d'un coup imparfait (meilleur coup et meilleure suite) et d'un bon coup (suite prévue).
	 */
	@Test
	fun comments() {
		val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "f7f6"))
		val vGame = Game(1, "", Player("A", null, null), Player("B", null, null), "*", null, null, null, null, kStandardFen, vMoves)
		val vAnalysis = listOf(
			PositionAnalysis(0, Score.Centipawns(30), "e2e4", listOf(EngineLine(1, 20, Score.Centipawns(30), listOf("e2e4", "e7e5")))),
			PositionAnalysis(1, Score.Centipawns(30), "e7e5", listOf(EngineLine(1, 20, Score.Centipawns(30), listOf("e7e5", "g1f3", "b8c6")))),
			PositionAnalysis(2, Score.Centipawns(150), "d2d4", listOf(EngineLine(1, 20, Score.Centipawns(150), listOf("d2d4")))),
		)
		val vReview = GameReview(
			listOf(MoveReview(0, MoveClass.Book, 0.0, 100.0, "e2e4"), MoveReview(1, MoveClass.Mistake, 0.15, 40.0, "e7e5")),
			100.0, 40.0, emptyList(), null,
		)
		assertNull(MoveComments.of(vGame, vAnalysis, vReview, 0))
		val vBad = MoveComments.of(vGame, vAnalysis, vReview, 2)!!
		assertEquals("f6", vBad.san)
		assertEquals(MoveClass.Mistake, vBad.moveClass)
		assertEquals("e5", vBad.bestMove)
		assertEquals(CommentLine.Best, vBad.lineKind)
		assertEquals("1… e5 2. Nf3 Nc6", vBad.line)
		val vGood = MoveComments.of(vGame, vAnalysis, vReview, 1)!!
		assertEquals("e4", vGood.san)
		assertEquals(MoveClass.Book, vGood.moveClass)
		assertNull(vGood.bestMove)
		assertEquals(CommentLine.Expected, vGood.lineKind)
		assertEquals("1… e5 2. Nf3 Nc6", vGood.line)
	}
}
