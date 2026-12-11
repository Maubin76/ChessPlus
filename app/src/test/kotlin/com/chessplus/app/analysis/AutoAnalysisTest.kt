package com.chessplus.app.analysis

import com.chessplus.analysis.chesscom.ArchiveGame
import com.chessplus.analysis.game.Player
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Tests du choix des parties de l'analyse automatique.
 */
class AutoAnalysisTest {
	/** Heure de référence : 11 décembre 2026, 3 h. */
	private val kNow = 1797300000000L

	/**
	 * Partie terminée [inHoursAgo] heures avant [kNow].
	 */
	private fun game(inId: Long, inHoursAgo: Double): ArchiveGame =
		ArchiveGame(inId, "", Player("A", null, null), Player("B", null, null), "1-0", ((kNow - inHoursAgo * 3_600_000).toLong()) / 1000, "180+2", "blitz", "", kStandardFen, "")

	/**
	 * Seules les parties des dernières 24 heures, ni analysées ni dans la file, sont retenues, les plus anciennes d'abord.
	 */
	@Test
	fun selectsLastDay() {
		val vGames = listOf(game(1, 1.0), game(2, 23.5), game(3, 24.5), game(4, 5.0), game(5, 2.0), game(6, 30.0))
		val vSelected = AutoAnalysis.selectGames(vGames, setOf(4L), { it == 5L }, kNow)
		assertEquals(listOf(2L, 1L), vSelected.map { it.id })
	}

	/**
	 * Sous le seuil, l'analyse est sautée, sauf en charge ; sans seuil ou niveau inconnu, elle part.
	 */
	@Test
	fun batteryThreshold() {
		assertTrue(AutoAnalysis.batteryAllows(30, false, 30))
		assertFalse(AutoAnalysis.batteryAllows(29, false, 30))
		assertTrue(AutoAnalysis.batteryAllows(10, true, 30))
		assertTrue(AutoAnalysis.batteryAllows(5, false, 0))
		assertTrue(AutoAnalysis.batteryAllows(-1, false, 70))
	}

	/**
	 * Rien à faire sans partie récente.
	 */
	@Test
	fun nothingRecent() {
		assertEquals(emptyList(), AutoAnalysis.selectGames(listOf(game(1, 48.0)), emptySet(), { false }, kNow))
	}
}
