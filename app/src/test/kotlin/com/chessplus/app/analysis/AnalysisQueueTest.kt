package com.chessplus.app.analysis

import com.chessplus.analysis.engine.Engine
import com.chessplus.analysis.engine.EngineException
import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.EngineResult
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.AnalysisSpeed
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.OpeningBook
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.core.rules.kStandardFen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests de la file d'analyse, avec un moteur et des dépendances simulés.
 */
class AnalysisQueueTest {
	/**
	 * Moteur simulé : évalue toujours +0.30 ; la première analyse attend [gate] si elle est fournie
	 * (partie bloquée en cours d'analyse).
	 *
	 * @property gate verrou de la première analyse, ou null.
	 */
	private class FakeEngine(private val gate: CompletableDeferred<Unit>? = null) : Engine {
		/** Vrai tant que la première analyse n'a pas commencé. */
		@Volatile
		private var first = true

		/** Fils de calcul demandés, dans l'ordre. */
		val threads: MutableList<Int> = Collections.synchronizedList(mutableListOf())

		/** Vrai une fois le moteur arrêté. */
		@Volatile
		var closed = false

		override suspend fun newGame() = Unit

		override suspend fun analyze(inStartFen: String, inMoves: List<String>, inDepth: Int, inLineCount: Int, inMaxTimeMs: Long?): EngineResult {
			if (first) {
				first = false
				gate?.await()
			}
			delay(1)
			return EngineResult(listOf(EngineLine(1, inDepth, Score.Centipawns(30), listOf("a2a3"))), "a2a3")
		}

		override suspend fun setThreads(inThreads: Int) {
			threads.add(inThreads)
		}

		override fun close() {
			closed = true
		}
	}

	/**
	 * Dépendances simulées : notent les parties enregistrées et les appels au service.
	 *
	 * @property engine moteur fourni, ou null pour un moteur qui ne démarre pas.
	 */
	private class FakeHost(private val engine: FakeEngine?) : AnalysisQueueHost {
		/** Parties enregistrées, dans l'ordre. */
		val saved: MutableList<Long> = Collections.synchronizedList(mutableListOf())

		/** Nombres de parties annoncés par [onBatchDone]. */
		val batches: MutableList<Int> = Collections.synchronizedList(mutableListOf())

		/** Séries annoncées sans bruit (analyse automatique seulement). */
		val quiet: MutableList<Boolean> = Collections.synchronizedList(mutableListOf())

		/** Nombre d'appels à [onActive]. */
		@Volatile
		var actives = 0

		override val speed = AnalysisSpeed.Fast
		override val fullThreads = 7
		override val backgroundThreads = 4

		override suspend fun startEngine(): Engine = engine ?: throw EngineException("absent")

		override fun engineAvailable() = true

		override suspend fun openingBook() = OpeningBook(emptyMap())

		override suspend fun save(inGame: Game, inAnalysis: List<PositionAnalysis>, inReview: GameReview) {
			assertEquals(inGame.moves.size + 1, inAnalysis.size)
			saved.add(inGame.id)
		}

		override fun onActive() {
			actives++
		}

		override fun onBatchDone(inCount: Int, inQuiet: Boolean) {
			batches.add(inCount)
			quiet.add(inQuiet)
		}
	}

	/** Portée de la file pendant un test. */
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

	/**
	 * Arrête le travail en cours après chaque test.
	 */
	@AfterTest
	fun tearDown() {
		scope.cancel()
	}

	/**
	 * Partie de trois coups.
	 */
	private fun game(inId: Long): Game =
		Game(inId, "", Player("A$inId", null, null), Player("B$inId", null, null), "*", null, null, null, null, kStandardFen, GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "g1f3")))

	/**
	 * Attend que la file soit au repos, série terminée et moteur arrêté.
	 */
	private suspend fun awaitIdle(inQueue: AnalysisQueue, inEngine: FakeEngine?) = withTimeout(10_000) {
		inQueue.state.first { !it.active && it.batchTotal == 0 }
		while (inEngine != null && !inEngine.closed) delay(5)
	}

	/**
	 * Attend que la partie [inId] soit en cours d'analyse.
	 */
	private suspend fun awaitCurrent(inQueue: AnalysisQueue, inId: Long) = withTimeout(10_000) {
		inQueue.state.first { it.current?.game?.id == inId }
	}

	/**
	 * Les parties sont analysées l'une après l'autre, dans l'ordre, sur la moitié des cœurs ; la fin de
	 * la série est annoncée une fois, avec le nombre de parties, et le moteur est arrêté.
	 */
	@Test
	fun sequential() = runBlocking<Unit> {
		val vEngine = FakeEngine()
		val vHost = FakeHost(vEngine)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.enqueue(game(1))
		vQueue.enqueue(game(2))
		vQueue.enqueue(game(1))
		assertTrue(vQueue.state.value.contains(2))
		awaitIdle(vQueue, vEngine)
		assertEquals(listOf(1L, 2L), vHost.saved)
		assertEquals(listOf(2), vHost.batches)
		assertEquals(listOf(false), vHost.quiet)
		assertTrue(vHost.actives >= 2)
		assertEquals(listOf(4), vEngine.threads)
		assertEquals(2L, vQueue.state.value.lastSavedId)
	}

	/**
	 * Une série faite seulement de parties de l'analyse automatique est annoncée sans bruit ; une partie
	 * demandée par le joueur rend la série suivante normale.
	 */
	@Test
	fun quietBatch() = runBlocking<Unit> {
		val vEngine = FakeEngine()
		val vHost = FakeHost(vEngine)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.enqueue(game(1), inQuiet = true)
		vQueue.enqueue(game(2), inQuiet = true)
		awaitIdle(vQueue, vEngine)
		vEngine.closed = false
		vQueue.enqueue(game(3), inQuiet = true)
		vQueue.enqueue(game(4))
		awaitIdle(vQueue, vEngine)
		assertEquals(listOf(2, 2), vHost.batches)
		assertEquals(listOf(true, false), vHost.quiet)
	}

	/**
	 * Une partie affichée jusqu'au bout de son analyse a tous les cœurs sauf un, et sa fin n'est pas
	 * annoncée par une notification.
	 */
	@Test
	fun focusedGame() = runBlocking<Unit> {
		val vEngine = FakeEngine()
		val vHost = FakeHost(vEngine)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.focus(1)
		vQueue.enqueue(game(1), inFront = true)
		awaitIdle(vQueue, vEngine)
		assertEquals(listOf(1L), vHost.saved)
		assertEquals(emptyList(), vHost.batches)
		assertEquals(listOf(7), vEngine.threads)
	}

	/**
	 * Une partie mise en tête interrompt la partie en cours, qui est reprise juste après elle.
	 */
	@Test
	fun preemption() = runBlocking<Unit> {
		val vEngine = FakeEngine(CompletableDeferred())
		val vHost = FakeHost(vEngine)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.enqueue(game(1))
		vQueue.enqueue(game(3))
		awaitCurrent(vQueue, 1)
		vQueue.enqueue(game(2), inFront = true)
		assertEquals(listOf(2L, 1L, 3L), vQueue.state.value.pending.map { it.id })
		awaitIdle(vQueue, vEngine)
		assertEquals(listOf(2L, 1L, 3L), vHost.saved)
		assertEquals(listOf(3), vHost.batches)
	}

	/**
	 * Une partie retirée de l'attente n'est pas analysée et sort du compte de la série.
	 */
	@Test
	fun remove() = runBlocking<Unit> {
		val vGate = CompletableDeferred<Unit>()
		val vEngine = FakeEngine(vGate)
		val vHost = FakeHost(vEngine)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.enqueue(game(1))
		vQueue.enqueue(game(2))
		vQueue.enqueue(game(3))
		awaitCurrent(vQueue, 1)
		vQueue.remove(2)
		assertEquals(2, vQueue.state.value.batchTotal)
		vGate.complete(Unit)
		awaitIdle(vQueue, vEngine)
		assertEquals(listOf(1L, 3L), vHost.saved)
		assertEquals(listOf(2), vHost.batches)
	}

	/**
	 * Arrêter la file abandonne la partie en cours et retire les autres, sans rien enregistrer ni annoncer.
	 */
	@Test
	fun stop() = runBlocking<Unit> {
		val vEngine = FakeEngine(CompletableDeferred())
		val vHost = FakeHost(vEngine)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.enqueue(game(1))
		vQueue.enqueue(game(2))
		awaitCurrent(vQueue, 1)
		vQueue.stop()
		awaitIdle(vQueue, vEngine)
		assertEquals(emptyList(), vHost.saved)
		assertEquals(emptyList(), vHost.batches)
		assertNull(vQueue.state.value.error)
	}

	/**
	 * Un moteur qui ne démarre pas arrête la file avec une erreur, effacée au prochain ajout.
	 */
	@Test
	fun engineError() = runBlocking<Unit> {
		val vHost = FakeHost(null)
		val vQueue = AnalysisQueue(scope, vHost)
		vQueue.enqueue(game(1))
		vQueue.enqueue(game(2))
		awaitIdle(vQueue, null)
		assertEquals(EngineError.Failed, vQueue.state.value.error)
		assertFalse(vQueue.state.value.active)
		assertEquals(emptyList(), vHost.saved)
		vQueue.clearError()
		assertNull(vQueue.state.value.error)
	}
}
