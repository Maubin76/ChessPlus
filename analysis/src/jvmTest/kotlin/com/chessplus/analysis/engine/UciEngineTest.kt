package com.chessplus.analysis.engine

import com.chessplus.core.rules.kStandardFen
import kotlinx.coroutines.runBlocking
import java.io.StringWriter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/**
 * Tests du dialogue UCI, avec un moteur simulé dont les réponses sont écrites à l'avance.
 */
class UciEngineTest {
	/**
	 * Crée un moteur simulé.
	 *
	 * @param inReplies réponses du moteur, une par ligne.
	 * @param inCommands reçoit les commandes envoyées.
	 * @return le moteur.
	 */
	private fun engine(inReplies: String, inCommands: StringWriter): UciEngine =
		UciEngine(inReplies.trimIndent().reader().buffered(), inCommands)

	/**
	 * Initialisation : options envoyées entre « uciok » et « readyok ».
	 */
	@Test
	fun initialize() = runBlocking {
		val vCommands = StringWriter()
		engine("id name Stockfish 19\noption name Threads type spin\nuciok\nreadyok", vCommands).initialize(mapOf("Threads" to "4", "Hash" to "128"))
		assertEquals("uci\nsetoption name Threads value 4\nsetoption name Hash value 128\nisready\n", vCommands.toString())
	}

	/**
	 * Analyse : lignes de la dernière profondeur, classées, meilleur coup, MultiPV réglé une seule fois.
	 */
	@Test
	fun analyze() = runBlocking {
		val vCommands = StringWriter()
		val vEngine = engine(
			"""
			info depth 1 seldepth 1 multipv 1 score cp 20 pv e7e5
			info depth 1 seldepth 1 multipv 2 score cp 10 pv c7c5
			info depth 2 seldepth 2 multipv 2 score cp -32 pv c7c5 g1f3
			info depth 2 seldepth 2 multipv 1 score cp -28 lowerbound pv e7e5
			info depth 2 seldepth 2 multipv 1 score cp -28 pv e7e5 g1f3
			bestmove e7e5 ponder g1f3
			info depth 1 multipv 1 score cp 30 pv g1f3
			bestmove g1f3
			""",
			vCommands,
		)
		val vResult = vEngine.analyze(kStandardFen, listOf("e2e4"), 2, 2)
		assertEquals("e7e5", vResult.bestMove)
		assertEquals(
			listOf(EngineLine(1, 2, Score.Centipawns(-28), listOf("e7e5", "g1f3")), EngineLine(2, 2, Score.Centipawns(-32), listOf("c7c5", "g1f3"))),
			vResult.lines,
		)
		vEngine.analyze(kStandardFen, listOf("e2e4", "e7e5"), 1, 2, 500)
		assertEquals(
			"setoption name MultiPV value 2\nposition fen $kStandardFen moves e2e4\ngo depth 2\n" +
				"position fen $kStandardFen moves e2e4 e7e5\ngo depth 1 movetime 500\n",
			vCommands.toString(),
		)
	}

	/**
	 * Position déjà mat : pas de meilleur coup, évaluation « mat 0 ».
	 */
	@Test
	fun checkmate() = runBlocking {
		val vResult = engine("info depth 0 score mate 0\nbestmove (none)", StringWriter()).analyze(kStandardFen, emptyList(), 18, 1)
		assertNull(vResult.bestMove)
		assertEquals(listOf(EngineLine(1, 0, Score.Mate(0, false), emptyList())), vResult.lines)
	}

	/**
	 * Moteur arrêté en cours d'analyse : erreur affichable.
	 */
	@Test
	fun engineStopped() {
		assertFailsWith<EngineException> {
			runBlocking { engine("info depth 1 score cp 10 pv e2e4", StringWriter()).analyze(kStandardFen, emptyList(), 18, 1) }
		}
	}

	/**
	 * Changement du nombre de fils entre deux analyses : option envoyée, moteur prêt.
	 */
	@Test
	fun setThreads() = runBlocking {
		val vCommands = StringWriter()
		engine("readyok", vCommands).setThreads(3)
		assertEquals("setoption name Threads value 3\nisready\n", vCommands.toString())
	}
}
