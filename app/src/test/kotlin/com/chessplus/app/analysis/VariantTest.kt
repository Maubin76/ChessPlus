package com.chessplus.app.analysis

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Tests des variantes explorées sur l'écran d'analyse.
 */
class VariantTest {
	/** Coups de la partie : 1. e4 e5 2. Nf3 Nc6. */
	private val kMoves = listOf("e2e4", "e7e5", "g1f3", "b8c6")

	/** Partie, avec des pendules. */
	private val kGame = Game(1, "", Player("A", 1500, null), Player("B", 1500, null), "*", null, null, "180", null, kStandardFen, GameReplay.replay(kStandardFen, kMoves, listOf(1790, 1780, 1770, 1760)))

	/**
	 * Analyse simulée d'une position : +0,30 pour les blancs, meilleur coup donné.
	 */
	private fun position(inPly: Int, inBest: String = "a2a3", inScore: Int = 30) =
		PositionAnalysis(inPly, Score.Centipawns(inScore), inBest, listOf(EngineLine(1, 18, Score.Centipawns(inScore), listOf(inBest))))

	/** Analyse de la partie : le coup joué est toujours le meilleur. */
	private val kAnalysis = (0..kMoves.size).map { position(it, kMoves.getOrElse(it) { "a2a3" }) }

	/**
	 * Le coup suivant de la partie avance simplement, sans variante.
	 */
	@Test
	fun followsGame() {
		val vStep = Variants.play(kGame, kAnalysis, null, 2, "g1f3")
		assertNull(vStep.variant)
		assertEquals(3, vStep.ply)
	}

	/**
	 * Un autre coup ouvre une variante : embranchement, coups de la partie gardés avec leurs pendules,
	 * coup de la variante sans pendule, analyses des positions communes reprises de la partie.
	 */
	@Test
	fun opensVariant() {
		val vStep = Variants.play(kGame, kAnalysis, null, 2, "f1c4")
		val vVariant = assertNotNull(vStep.variant)
		assertEquals(2, vVariant.branchPly)
		assertEquals(3, vStep.ply)
		assertEquals(listOf("e4", "e5", "Bc4"), vVariant.game.moves.map { it.san })
		assertEquals(listOf(1790, 1780, null), vVariant.game.moves.map { it.clockTenths })
		assertEquals(kAnalysis.take(3), vVariant.analysis)
	}

	/**
	 * Prolonger la variante, revenir en arrière et jouer autre chose remplace la suite ; rejouer le coup
	 * suivant de la variante avance ; revenir sur un coup de la partie quitte la variante.
	 */
	@Test
	fun extendsAndReplaces() {
		val vFirst = assertNotNull(Variants.play(kGame, kAnalysis, null, 2, "f1c4").variant)
		val vSecond = assertNotNull(Variants.play(kGame, kAnalysis, vFirst, 3, "g8f6").variant)
		assertEquals(listOf("e4", "e5", "Bc4", "Nf6"), vSecond.game.moves.map { it.san })
		val vSame = Variants.play(kGame, kAnalysis, vSecond, 3, "g8f6")
		assertSame(vSecond, vSame.variant)
		assertEquals(4, vSame.ply)
		val vReplaced = assertNotNull(Variants.play(kGame, kAnalysis, vSecond, 3, "f8c5").variant)
		assertEquals(listOf("e4", "e5", "Bc4", "Bc5"), vReplaced.game.moves.map { it.san })
		val vBack = Variants.play(kGame, kAnalysis, vSecond, 2, "g1f3")
		assertNull(vBack.variant)
		assertEquals(3, vBack.ply)
	}

	/**
	 * Suite à jouer : depuis la position avant un coup imparfait, depuis la position obtenue après un bon
	 * coup, quatre demi-coups au plus ; rien pour la position de départ ou un coup pas encore classé.
	 */
	@Test
	fun bestLine() {
		val vLine = listOf("g1f3", "b8c6", "f1b5", "a7a6", "b5a4")
		val vAnalysis = listOf(position(0, "e2e4"), position(1, "e7e5"), position(2, "g1f3").copy(lines = listOf(EngineLine(1, 18, Score.Centipawns(30), vLine))), position(3, "b8c6"))
		val vVariant = assertNotNull(Variants.play(kGame, kAnalysis, null, 2, "f1c4").variant)
		val vAnalyzed = vVariant.copy(analysis = vAnalysis.take(3) + position(3, "g8f6", -300))
		val vReview = Variants.review(vAnalyzed, GameReviewer(null))
		// 3. Bc4 est une gaffe : la meilleure suite part de la position avant le coup.
		assertEquals(BestLine(2, vLine.take(4)), Variants.bestLine(vAnalyzed.analysis, vReview, 3))
		// 2… e5 est le meilleur coup : la suite prévue part de la position obtenue.
		assertEquals(2, Variants.bestLine(vAnalyzed.analysis, vReview, 2)?.startPly)
		assertNull(Variants.bestLine(vAnalyzed.analysis, vReview, 0))
		assertNull(Variants.bestLine(vAnalyzed.analysis, vReview, 4))
	}

	/**
	 * Un coup illégal est refusé.
	 */
	@Test
	fun illegalMove() {
		assertFailsWith<IllegalArgumentException> { Variants.play(kGame, kAnalysis, null, 2, "e1e3") }
	}

	/**
	 * Bilan des coups déjà analysés : coup de la variante classé dès que la position qui le suit est analysée.
	 */
	@Test
	fun reviewOfAnalyzedMoves() {
		val vVariant = assertNotNull(Variants.play(kGame, kAnalysis, null, 2, "f1c4").variant)
		assertEquals(2, Variants.review(vVariant, GameReviewer(null))?.moves?.size)
		// Après Bc4, les blancs perdent tout leur avantage : -3,00 alors que g1f3 gardait +0,30.
		val vAnalyzed = vVariant.copy(analysis = vVariant.analysis + position(3, "g8f6", -300))
		val vReview = assertNotNull(Variants.review(vAnalyzed, GameReviewer(null)))
		assertEquals(3, vReview.moves.size)
		assertEquals(MoveClass.Blunder, vReview.moves[2].moveClass)
	}
}
