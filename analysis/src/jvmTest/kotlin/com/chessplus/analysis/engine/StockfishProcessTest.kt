package com.chessplus.analysis.engine

import com.chessplus.core.rules.kStandardFen
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Test avec le vrai Stockfish, lancé par la commande de la variable d'environnement STOCKFISH_COMMAND
 * (par exemple le binaire Windows natif, jamais le binaire Android sous émulation, beaucoup trop lent).
 * Ignoré si la variable n'est pas définie.
 */
class StockfishProcessTest {
	/**
	 * Position de départ analysée à faible profondeur : deux lignes, un meilleur coup, une évaluation modérée.
	 */
	@Test
	fun analyzeStartPosition() = runBlocking {
		val vCommand = System.getenv("STOCKFISH_COMMAND")
		assumeTrue("STOCKFISH_COMMAND non défini", !vCommand.isNullOrBlank())
		UciEngine.start(vCommand.trim().split(Regex("\\s+")), mapOf("Threads" to "2", "Hash" to "32")).use { vEngine ->
			vEngine.newGame()
			val vResult = vEngine.analyze(kStandardFen, emptyList(), 12, 2)
			assertEquals(2, vResult.lines.size)
			assertTrue(vResult.bestMove != null && vResult.bestMove == vResult.lines[0].pv.first())
			val vScore = vResult.lines[0].score
			assertTrue(vScore is Score.Centipawns && vScore.value in -100..100, "évaluation de la position de départ : $vScore")
		}
	}
}
