package com.chessplus.analysis.chesscom

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Test avec la vraie API de Chess.com : dernières parties du joueur de la variable d'environnement
 * CHESSCOM_USERNAME, toutes rejouables. Ignoré si la variable n'est pas définie (pas de réseau en CI).
 */
class RecentGamesIntegrationTest {
	/**
	 * Les dernières parties arrivent triées, et chacune se rejoue sans erreur.
	 */
	@Test
	fun fetchAndReplay() = runBlocking {
		val vUsername = System.getenv("CHESSCOM_USERNAME")
		assumeTrue("CHESSCOM_USERNAME non défini", !vUsername.isNullOrBlank())
		val vGames = ChessComClient(userAgent = "ChessPlus-tests").fetchRecentGames(vUsername)
		println("${vGames.size} parties, la plus récente : ${vGames.firstOrNull()?.url}")
		assertTrue(vGames.isNotEmpty())
		assertTrue(vGames.zipWithNext().all { (vFirst, vSecond) -> vFirst.endTime >= vSecond.endTime })
		vGames.forEach { vGame ->
			val vFull = vGame.toGame()
			assertTrue(vFull.moves.isNotEmpty(), "Partie vide : ${vGame.url}")
			assertTrue(vFull.moves.all { it.clockTenths != null } || vGame.timeClass == "daily", "Pendules manquantes : ${vGame.url}")
		}
	}
}
