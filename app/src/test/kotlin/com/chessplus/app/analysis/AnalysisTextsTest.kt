package com.chessplus.app.analysis

import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.rules.kStandardFen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests des formats de l'analyse (repris de NotationTest et ArchiveGameTest d'AnalyzePlus ; les mots
 * eux-mêmes viennent des ressources Android).
 */
class AnalysisTextsTest {
	/**
	 * Évaluations : virgule décimale, mats, résultat d'une position de mat ; barre d'évaluation.
	 */
	@Test
	fun scores() {
		assertEquals("+0,35", formatScore(Score.Centipawns(35)))
		assertEquals("-1,2", formatScore(Score.Centipawns(-123), 1))
		assertEquals("#3", formatScore(Score.Mate(3, true)))
		assertEquals("#-2", formatScore(Score.Mate(2, false)))
		assertEquals("1-0", formatScore(Score.Mate(0, true)))
		assertEquals("0-1", formatScore(Score.Mate(0, false)))
		assertEquals("1,8", formatBarScore(Score.Centipawns(-180)))
		assertEquals("12", formatBarScore(Score.Centipawns(1234)))
		assertEquals("#3", formatBarScore(Score.Mate(3, false)))
		assertEquals("92,4", formatAccuracy(92.4))
	}

	/**
	 * Cadences, dates et types de partie.
	 */
	@Test
	fun gameTexts() {
		assertEquals(TimeControl(180, 0, 0), TimeControl.parse("180"))
		assertEquals(TimeControl(180, 2, 0), TimeControl.parse("180+2"))
		assertEquals(TimeControl(0, 0, 3), TimeControl.parse("1/259200"))
		assertNull(TimeControl.parse("Texte inconnu"))
		assertEquals("09/12/2026", formatGameDate("2026.12.09"))
		assertEquals("hier", formatGameDate("hier"))
		assertEquals(GameKind.Live, gameKindOf("https://www.chess.com/game/live/189134040280"))
		assertEquals(GameKind.Daily, gameKindOf("https://www.chess.com/game/daily/42"))
		assertNull(gameKindOf(""))
	}

	/**
	 * Ancienneté d'une partie.
	 */
	@Test
	fun elapsed() {
		val vNow = 1_000_000_000_000L
		assertEquals(ElapsedUnit.Now to 0L, elapsedOf(vNow - 30_000, vNow))
		assertEquals(ElapsedUnit.Minutes to 12L, elapsedOf(vNow - 12 * 60_000, vNow))
		assertEquals(ElapsedUnit.Hours to 3L, elapsedOf(vNow - 3 * 3_600_000, vNow))
		assertEquals(ElapsedUnit.Yesterday to 1L, elapsedOf(vNow - 30 * 3_600_000L, vNow))
		assertEquals(ElapsedUnit.Days to 4L, elapsedOf(vNow - 4 * 86_400_000L, vNow))
	}

	/**
	 * Pendules : temps après le dernier coup de chaque camp, ou cadence de départ.
	 */
	@Test
	fun clocks() {
		val vMoves = GameReplay.replay(kStandardFen, listOf("e2e4", "e7e5", "g1f3"), listOf(1795, 1790, 94))
		val vGame = Game(1, "", Player("A", null, null), Player("B", null, null), "*", null, null, "180", null, kStandardFen, vMoves)
		assertEquals("3:00", clockAt(vGame, 0, true))
		assertEquals("2:59", clockAt(vGame, 1, true))
		assertEquals("3:00", clockAt(vGame, 1, false))
		assertEquals("2:59", clockAt(vGame, 2, false))
		assertEquals("0:09.4", clockAt(vGame, 3, true))
		assertNull(clockAt(vGame.copy(timeControl = "1/86400", moves = emptyList()), 0, true))
	}

	/**
	 * Issue d'une partie du point de vue de chaque camp.
	 */
	@Test
	fun outcomes() {
		assertEquals(Outcome.Win, outcome("1-0", false))
		assertEquals(Outcome.Loss, outcome("1-0", true))
		assertEquals(Outcome.Win, outcome("0-1", true))
		assertEquals(Outcome.Draw, outcome("1/2-1/2", false))
		assertEquals(Outcome.Unknown, outcome("*", false))
	}
}
