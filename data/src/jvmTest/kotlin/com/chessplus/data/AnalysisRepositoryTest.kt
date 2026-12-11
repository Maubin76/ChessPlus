package com.chessplus.data

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.MoveReview
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.core.rules.kStandardFen
import com.chessplus.data.analysis.AnalysisCodec
import com.chessplus.data.analysis.AnalysisRepository
import com.chessplus.data.analysis.MistakeRef
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests de l'enregistrement des parties analysées (base utilisateur v6).
 */
class AnalysisRepositoryTest {
	/** Base testée. */
	private val database = TestDatabases.user()

	/** Dépôt testé. */
	private val repository = AnalysisRepository(database)

	/**
	 * Ferme la base après chaque test.
	 */
	@AfterTest
	fun close() {
		database.close()
	}

	/**
	 * Crée une partie de quatre demi-coups (1. e4 e5 2. Nf3 f6), avec ou sans pendules.
	 */
	private fun game(inId: Long, inClocks: List<Int> = listOf(1795, 1790, 1780, 1700)): Game = Game(
		inId, "https://www.chess.com/game/live/$inId", Player("Blanc", 1210, null), Player("Noir", null, "GM"), "1-0",
		"Blanc won on time", "2026.12.09", "180", "C40", kStandardFen,
		GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "g1f3", "f7f6"), inClocks),
	)

	/**
	 * Analyse des cinq positions de [game] : centièmes de pion, mat, variante longue, partie finie.
	 */
	private val analysis = listOf(
		PositionAnalysis(0, Score.Centipawns(30), "e2e4", listOf(EngineLine(1, 20, Score.Centipawns(30), listOf("e2e4", "e7e5")), EngineLine(2, 20, Score.Centipawns(25), listOf("d2d4")))),
		PositionAnalysis(1, Score.Centipawns(30), "e7e5", listOf(EngineLine(1, 20, Score.Centipawns(30), listOf("e7e5")))),
		PositionAnalysis(2, Score.Centipawns(-10), "g1f3", listOf(EngineLine(1, 19, Score.Centipawns(-10), List(12) { if (it % 2 == 0) "g1f3" else "b8c6" }))),
		PositionAnalysis(3, Score.Mate(5, true), "b8c6", listOf(EngineLine(1, 18, Score.Mate(5, true), listOf("b8c6")))),
		PositionAnalysis(4, Score.Mate(0, false), null, listOf(EngineLine(1, 0, Score.Mate(0, false), emptyList()))),
	)

	/** Bilan de [game] : le dernier coup est une gaffe. */
	private val review = GameReview(
		listOf(
			MoveReview(0, MoveClass.Book, 0.0, 100.0, "e2e4"),
			MoveReview(1, MoveClass.Book, 0.0, 100.0, "e7e5"),
			MoveReview(2, MoveClass.Best, 0.0, 100.0, "g1f3"),
			MoveReview(3, MoveClass.Blunder, 0.3, 20.0, "b8c6"),
		),
		95.5, 60.25, emptyList(), null,
	)

	/** Vérifie l'aller-retour d'une partie analysée : joueurs, en-têtes, coups, pendules, analyses, classifications. */
	@Test
	fun saveAndLoad() = runBlocking<Unit> {
		repository.save(game(42), analysis, review, 1_000L)
		val vSaved = repository.load(42)!!
		assertEquals(game(42), vSaved.game)
		assertEquals(1_000L, vSaved.analyzedAt)
		assertEquals(95.5, vSaved.whiteAccuracy)
		assertEquals(60.25, vSaved.blackAccuracy)
		assertEquals(listOf(MoveClass.Book, MoveClass.Book, MoveClass.Best, MoveClass.Blunder), vSaved.moveClasses)
		assertEquals(analysis.map { it.copy(lines = it.lines.map { vLine -> vLine.copy(pv = vLine.pv.take(AnalysisRepository.kMaxPvLength)) }) }, vSaved.analysis)
		assertEquals(8, vSaved.analysis[2].lines[0].pv.size, "variantes tronquées à 8 coups")
		assertEquals(emptySet(), vSaved.solved)
		assertNull(repository.load(7))
		repository.save(game(43, emptyList()), analysis, review, 2_000L)
		assertEquals(listOf<Int?>(null, null, null, null), repository.load(43)!!.game.moves.map { it.clockTenths }, "partie sans pendules")
		assertEquals(listOf(43L, 42L), repository.observeSummaries().first().map { it.id }, "les plus récentes d'abord")
	}

	/** Vérifie les erreurs retrouvées, gardées quand la partie est analysée de nouveau. */
	@Test
	fun solvedMoves() = runBlocking<Unit> {
		repository.save(game(42), analysis, review, 1_000L)
		repository.markSolved(42, 3, 1_500L)
		repository.markSolved(42, 3, 1_600L)
		assertEquals(setOf(3), repository.load(42)!!.solved)
		repository.save(game(42), analysis, review.copy(whiteAccuracy = 80.0), 2_000L)
		val vSaved = repository.load(42)!!
		assertEquals(80.0, vSaved.whiteAccuracy, "la nouvelle analyse remplace la précédente")
		assertEquals(setOf(3), vSaved.solved, "les erreurs retrouvées sont gardées")
		assertEquals(1, repository.observeSummaries().first().size)
	}

	/** Vérifie qu'au plus 50 parties sont gardées, avec leurs positions et leurs erreurs retrouvées. */
	@Test
	fun keepsLatestGames() = runBlocking<Unit> {
		for (vId in 1L..AnalysisRepository.kMaxGames + 2) {
			repository.save(game(vId), analysis, review, vId * 1_000L)
			repository.markSolved(vId, 3, vId * 1_000L)
		}
		val vSummaries = repository.observeSummaries().first()
		assertEquals(AnalysisRepository.kMaxGames, vSummaries.size)
		assertEquals(AnalysisRepository.kMaxGames + 2L, vSummaries.first().id)
		assertNull(repository.load(1))
		assertNull(repository.load(2))
		assertEquals(emptyList(), database.analysisDao().getPositions(1))
		assertEquals(emptyList(), database.analysisDao().getSolvedMoves(2))
		assertEquals(setOf(3), repository.load(3)!!.solved)
	}

	/** Vérifie le codage texte des évaluations et des lignes du moteur. */
	@Test
	fun codec() {
		for (vScore in listOf(Score.Centipawns(-35), Score.Centipawns(0), Score.Mate(3, true), Score.Mate(0, false))) {
			assertEquals(vScore, AnalysisCodec.decodeScore(AnalysisCodec.encodeScore(vScore)))
		}
		val vLines = listOf(EngineLine(1, 20, Score.Centipawns(12), listOf("e2e4", "e7e5")), EngineLine(2, 20, Score.Mate(2, false), emptyList()))
		assertEquals(vLines, AnalysisCodec.decodeLines(AnalysisCodec.encodeLines(vLines, 8)))
		assertEquals(emptyList(), AnalysisCodec.decodeLines(""))
	}

	/**
	 * Vérifie les erreurs à rejouer : camp du joueur selon son pseudo, coups de ce camp seulement, erreurs
	 * retrouvées exclues, parties récentes d'abord, limitation à une partie.
	 */
	@Test
	fun mistakeRefs() = runBlocking<Unit> {
		// Partie 42 : gaffe des noirs au 4e demi-coup (indice 3). Partie 43, plus récente : erreurs des deux camps.
		repository.save(game(42), analysis, review, 1_000L)
		val vReview43 = review.copy(moves = review.moves.mapIndexed { vIndex, vMove -> if (vIndex == 2) vMove.copy(moveClass = MoveClass.Mistake) else vMove })
		repository.save(game(43).copy(white = Player("Autre", null, null)), analysis, vReview43, 2_000L)
		assertEquals(listOf(MistakeRef(43, 3, false), MistakeRef(42, 3, false)), repository.mistakeRefs("noir"), "coups des noirs (pseudo), partie récente d'abord")
		assertEquals(listOf(MistakeRef(42, 3, false)), repository.mistakeRefs("noir", inGameId = 42))
		assertEquals(listOf(MistakeRef(43, 2, true)), repository.mistakeRefs("", inGameId = 43, inWhite = true), "camp donné pour une partie")
		assertEquals(emptyList(), repository.mistakeRefs("inconnu"), "les parties où le joueur ne joue pas sont ignorées")
		repository.markSolved(43, 3, 3_000L)
		assertEquals(listOf(MistakeRef(42, 3, false)), repository.mistakeRefs("Noir"), "une erreur retrouvée sort de la liste")
		assertEquals(setOf(3), repository.observeSolved(43).first())
	}
}
