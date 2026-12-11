package com.chessplus.analysis.review

import com.chessplus.analysis.engine.Engine
import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.EngineResult
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.rules.kStandardFen
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests de l'analyse d'une partie, avec un moteur simulé.
 */
class GameAnalyzerTest {
	/**
	 * Moteur simulé : évalue toujours +0.50 pour le camp au trait et note les positions demandées.
	 */
	private class FakeEngine : Engine {
		/** Coups joués de chaque position demandée. */
		val requests = mutableListOf<List<String>>()

		/** Profondeur de chaque demande. */
		val depths = mutableListOf<Int>()

		/** Nombre d'appels à [newGame]. */
		var newGames = 0

		override suspend fun newGame() {
			newGames++
		}

		override suspend fun analyze(inStartFen: String, inMoves: List<String>, inDepth: Int, inLineCount: Int, inMaxTimeMs: Long?): EngineResult {
			requests.add(inMoves.toList())
			depths.add(inDepth)
			return EngineResult(listOf(EngineLine(1, inDepth, Score.Centipawns(50), listOf("a2a3"))), "a2a3")
		}

		override fun close() = Unit
	}

	/**
	 * Toutes les positions sont analysées dans l'ordre, et l'évaluation est ramenée au point de vue des blancs.
	 */
	@Test
	fun analyzeAllPositions() = runBlocking {
		val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "g1f3"))
		val vGame = Game(1, "", Player("A", null, null), Player("B", null, null), "*", null, null, null, null, kStandardFen, vMoves)
		val vEngine = FakeEngine()
		val vAnalysis = GameAnalyzer(vEngine).analyze(vGame, 10, 1).toList()
		assertEquals(1, vEngine.newGames)
		assertEquals(listOf(emptyList(), listOf("e2e4"), listOf("e2e4", "e7e5"), listOf("e2e4", "e7e5", "g1f3")), vEngine.requests)
		assertEquals(listOf(0, 1, 2, 3), vAnalysis.map { it.ply })
		// Blancs au trait aux demi-coups 0 et 2 : +0.50 ; noirs au trait aux demi-coups 1 et 3 : -0.50.
		assertEquals(listOf(50, -50, 50, -50), vAnalysis.map { (it.score as Score.Centipawns).value })
	}

	/**
	 * Deux passes : toutes les positions en rapide, puis la passe normale sauf les positions légères ;
	 * une seule nouvelle partie pour le moteur.
	 */
	@Test
	fun twoPasses() = runBlocking {
		val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "g1f3"))
		val vGame = Game(1, "", Player("A", null, null), Player("B", null, null), "*", null, null, null, null, kStandardFen, vMoves)
		val vEngine = FakeEngine()
		val vUpdates = GameAnalyzer(vEngine).analyzeInTwoPasses(vGame, 20, 1000, { setOf(0, 1) }).toList()
		assertEquals(1, vEngine.newGames)
		assertEquals(List(4) { AnalysisPass.Quick } + List(2) { AnalysisPass.Refine }, vUpdates.map { it.pass })
		assertEquals(listOf(0, 1, 2, 3, 2, 3), vUpdates.map { it.position.ply })
		assertEquals(List(4) { GameAnalyzer.kQuickDepth } + listOf(20, 20), vEngine.depths)
		assertEquals(listOf(50, -50), vUpdates.drop(4).map { (it.position.score as Score.Centipawns).value })
	}
}
