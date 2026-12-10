package com.chessplus.analysis.chesscom

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/**
 * Tests de la lecture des archives mensuelles de l'API publique (vraie réponse : trois parties
 * de Hikaru du 9 décembre 2026).
 */
class ArchiveGameTest {
	/** Parties de l'archive de test. */
	private val games = ChessComParser.parseArchive(javaClass.getResource("/archive-hikaru-2026-12.json")!!.readText())

	/**
	 * Lit un objet JSON.
	 *
	 * @param inText texte JSON.
	 * @return l'objet.
	 */
	private fun json(inText: String) = Json.parseToJsonElement(inText).jsonObject

	/**
	 * Résumé de chaque partie : identifiant, joueurs, résultat, cadence.
	 */
	@Test
	fun summaries() {
		assertEquals(listOf(189133507752, 189133722018, 189134040280), games.map { it.id })
		val vLast = games.last()
		assertEquals("Brave_spirit12", vLast.white.name)
		assertEquals(3499, vLast.black.rating)
		assertEquals("0-1", vLast.result)
		assertEquals("1-0", games[1].result)
		assertEquals("blitz", vLast.timeClass)
		assertEquals("180", vLast.timeControl)
		assertEquals(1796819845, vLast.endTime)
		assertTrue(vLast.isBlack("hikaru"))
		assertFalse(vLast.isBlack("Brave_spirit12"))
	}

	/**
	 * Partie complète : coups rejoués, temps restant de chaque coup, en-têtes du PGN.
	 */
	@Test
	fun fullGame() {
		val vGame = games.last().toGame()
		assertEquals(190, vGame.moves.size)
		assertEquals("8/8/8/K7/8/2P1q2Q/3kq3/8 w - - 6 96", vGame.moves.last().fenAfter)
		assertEquals("B22", vGame.eco)
		assertEquals("Hikaru won on time", vGame.termination)
		assertEquals("2026.12.09", vGame.date)
		// Dernier coup des noirs : 95... Kd2 {[%clk 0:00:01.3]}.
		assertEquals(13, vGame.moves.last().clockTenths)
		assertEquals("https://www.chess.com/game/live/189134040280", vGame.url)
	}

	/**
	 * Temps restant lu dans les commentaires, avec ou sans dixièmes.
	 */
	@Test
	fun clocks() {
		assertEquals(listOf(1799, 50, 36005), ArchiveGame.clocks("1. e4 {[%clk 0:02:59.9]} 1... e5 {[%clk 0:00:05]} 2. Nf3 {[%clk 1:00:00.5]}"))
	}

	/**
	 * Variantes et parties sans coups ignorées ; nulles reconnues.
	 */
	@Test
	fun filtering() {
		val vBase = """{"url":"https://www.chess.com/game/live/42","tcn":"mC","white":{"username":"A","result":"%s"},"black":{"username":"B","result":"agreed"},"rules":"%s"}"""
		assertNull(ArchiveGame.fromJson(json(vBase.format("agreed", "chess960"))))
		assertNull(ArchiveGame.fromJson(json(vBase.format("agreed", "chess").replace("\"tcn\":\"mC\",", ""))))
		assertEquals("1/2-1/2", ArchiveGame.fromJson(json(vBase.format("agreed", "chess")))?.result)
		assertFailsWith<ChessComException.Unreadable> { ChessComParser.parseArchive("pas du JSON") }
	}
}
