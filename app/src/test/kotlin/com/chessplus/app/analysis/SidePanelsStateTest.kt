package com.chessplus.app.analysis

import androidx.compose.runtime.MonotonicFrameClock
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests de l'ouverture des volets de l'écran d'analyse au balayage.
 */
class SidePanelsStateTest {
	/**
	 * Horloge d'images factice (une image toutes les 16 ms) : les animations s'exécutent hors de Compose.
	 */
	private object TestFrameClock : MonotonicFrameClock {
		/** Temps de la dernière image. */
		private var time = 0L

		override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
			time += 16_000_000L
			return onFrame(time)
		}
	}

	/**
	 * Exécute un test avec l'horloge factice.
	 */
	private fun test(inBlock: suspend () -> Unit) = runBlocking<Unit> { withContext(TestFrameClock) { inBlock() } }

	/**
	 * Vers la droite : le Bilan suit le doigt ; lâché au-delà de 30 %, il s'ouvre entièrement.
	 */
	@Test
	fun swipeRightOpensReview() = test {
		val vState = SidePanelsState()
		vState.drag(0.4f)
		assertEquals(0.4f, vState.review)
		assertEquals(0f, vState.moves)
		vState.settle()
		assertEquals(1f, vState.review)
	}

	/**
	 * Vers la gauche : les Coups ; lâché trop tôt, le volet se referme.
	 */
	@Test
	fun shortSwipeLeftCloses() = test {
		val vState = SidePanelsState()
		vState.drag(-0.2f)
		assertEquals(0.2f, vState.moves)
		vState.settle()
		assertEquals(0f, vState.moves)
	}

	/**
	 * Un volet ouvert se referme dans l'autre sens, sans ouvrir l'autre volet ; un seul volet à la fois.
	 */
	@Test
	fun openPanelClosesBackwards() = test {
		val vState = SidePanelsState(AnalysisPanel.Moves)
		vState.drag(0.5f)
		assertEquals(0.5f, vState.moves)
		assertEquals(0f, vState.review)
		vState.drag(0.8f)
		assertEquals(0f, vState.moves)
		assertEquals(0f, vState.review)
		vState.close()
		assertEquals(0f, vState.opening)
	}
}
