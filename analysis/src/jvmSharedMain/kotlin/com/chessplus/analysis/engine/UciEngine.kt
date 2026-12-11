package com.chessplus.analysis.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.Writer

/**
 * Moteur piloté par le protocole UCI, au travers de son entrée et de sa sortie standard.
 * Les demandes sont traitées une à la fois.
 *
 * @property input sortie du moteur (lignes reçues).
 * @property output entrée du moteur (commandes envoyées).
 * @property onClose libération des ressources (arrêt du processus) à la fermeture.
 */
class UciEngine(
	private val input: BufferedReader,
	private val output: Writer,
	private val onClose: () -> Unit = {},
) : Engine {
	companion object {
		/**
		 * Lance un moteur UCI comme processus et l'initialise.
		 *
		 * @param inCommand commande de lancement (exécutable et arguments).
		 * @param inOptions options UCI (« Threads », « Hash »...).
		 * @param inWorkingDir dossier de travail du processus, ou null.
		 * @return le moteur prêt à analyser.
		 * @throws EngineException si le moteur ne démarre pas.
		 */
		suspend fun start(inCommand: List<String>, inOptions: Map<String, String>, inWorkingDir: File? = null): UciEngine {
			val vProcess = try {
				withContext(Dispatchers.IO) {
					ProcessBuilder(inCommand).directory(inWorkingDir).redirectErrorStream(true).start()
				}
			} catch (vError: IOException) {
				throw EngineException("Impossible de lancer le moteur", vError)
			}
			val vEngine = UciEngine(vProcess.inputStream.bufferedReader(), vProcess.outputStream.bufferedWriter(), onClose = { vProcess.destroy() })
			try {
				vEngine.initialize(inOptions)
			} catch (vError: Throwable) {
				vEngine.close()
				throw vError
			}
			return vEngine
		}
	}

	/** Une seule demande à la fois : le protocole n'est pas multiplexé. */
	private val mutex = Mutex()

	/** Nombre de lignes de jeu actuellement réglé (option MultiPV), 0 si jamais réglé. */
	private var lineCount = 0

	/**
	 * Vérifie que le moteur parle UCI, règle ses options et attend qu'il soit prêt.
	 *
	 * @param inOptions options UCI.
	 * @throws EngineException si le moteur ne répond pas comme attendu.
	 */
	suspend fun initialize(inOptions: Map<String, String>) = exclusive {
		send("uci")
		waitFor("uciok")
		inOptions.forEach { (vName, vValue) -> send("setoption name $vName value $vValue") }
		send("isready")
		waitFor("readyok")
	}

	/**
	 * Change le nombre de fils de calcul (option UCI « Threads ») et attend que le moteur soit prêt.
	 */
	override suspend fun setThreads(inThreads: Int) = exclusive {
		send("setoption name Threads value $inThreads")
		send("isready")
		waitFor("readyok")
	}

	/**
	 * Prévient le moteur qu'une nouvelle partie commence.
	 */
	override suspend fun newGame() = exclusive {
		send("ucinewgame")
		send("isready")
		waitFor("readyok")
	}

	/**
	 * Analyse une position jusqu'à la profondeur demandée, ou jusqu'à la durée maximale si elle
	 * est atteinte avant (Stockfish s'arrête à la première limite atteinte). Si la coroutine est annulée, le moteur
	 * est arrêté (« stop ») et sa réponse consommée avant de propager l'annulation.
	 */
	override suspend fun analyze(inStartFen: String, inMoves: List<String>, inDepth: Int, inLineCount: Int, inMaxTimeMs: Long?): EngineResult = exclusive {
		if (inLineCount != lineCount) {
			send("setoption name MultiPV value $inLineCount")
			lineCount = inLineCount
		}
		val vMoves = if (inMoves.isEmpty()) "" else " moves ${inMoves.joinToString(" ")}"
		send("position fen $inStartFen$vMoves")
		send("go depth $inDepth" + (inMaxTimeMs?.let { " movetime $it" } ?: ""))
		val vLines = sortedMapOf<Int, EngineLine>()
		var vStopped = false
		var vBestLine: String? = null
		while (vBestLine == null) {
			val vLine = readLine()
			if (!vStopped && !currentCoroutineContext().isActive) {
				send("stop")
				vStopped = true
			}
			if (vLine.startsWith("bestmove")) {
				vBestLine = vLine
				continue
			}
			val vInfo = UciInfo.parse(vLine) ?: continue
			// Une borne n'est qu'une estimation provisoire : on garde la dernière évaluation exacte.
			if (!vInfo.bound || vInfo.rank !in vLines) {
				vLines[vInfo.rank] = EngineLine(vInfo.rank, vInfo.depth, vInfo.score, vInfo.pv)
			}
		}
		currentCoroutineContext().ensureActive()
		EngineResult(vLines.values.toList(), vBestLine.split(' ').getOrNull(1)?.takeIf { it != "(none)" })
	}

	/**
	 * Arrête le moteur.
	 */
	override fun close() {
		try {
			send("quit")
		} catch (_: Exception) {
			// Moteur déjà arrêté.
		}
		onClose()
	}

	/**
	 * Exécute un échange avec le moteur, seul et hors du fil principal.
	 *
	 * @param inBlock échange à exécuter.
	 * @return le résultat de l'échange.
	 */
	private suspend fun <T> exclusive(inBlock: suspend () -> T): T = mutex.withLock {
		withContext(Dispatchers.IO) { inBlock() }
	}

	/**
	 * Envoie une commande au moteur.
	 *
	 * @param inCommand commande UCI.
	 * @throws EngineException si le moteur est arrêté.
	 */
	private fun send(inCommand: String) {
		try {
			output.write(inCommand)
			output.write("\n")
			output.flush()
		} catch (vError: IOException) {
			throw EngineException("Le moteur s'est arrêté", vError)
		}
	}

	/**
	 * Lit la prochaine ligne du moteur.
	 *
	 * @return la ligne lue.
	 * @throws EngineException si le moteur est arrêté.
	 */
	private fun readLine(): String {
		try {
			return input.readLine() ?: throw EngineException("Le moteur s'est arrêté")
		} catch (vError: IOException) {
			throw EngineException("Le moteur s'est arrêté", vError)
		}
	}

	/**
	 * Lit les lignes du moteur jusqu'à la réponse attendue.
	 *
	 * @param inExpected réponse attendue (« uciok », « readyok »).
	 * @throws EngineException si le moteur s'arrête avant.
	 */
	private fun waitFor(inExpected: String) {
		while (readLine().trim() != inExpected) {
			// Lignes d'identification et d'options ignorées.
		}
	}
}
