package com.chessplus.app.analysis

import android.content.Context
import com.chessplus.analysis.engine.EngineException
import com.chessplus.analysis.engine.UciEngine
import java.io.File

/**
 * Lancement de Stockfish, installé avec l'application comme bibliothèque native (libstockfish.so,
 * extraite dans le dossier des bibliothèques de l'application). Repris d'AnalyzePlus.
 */
object Stockfish {
	/** Nom du binaire dans le dossier des bibliothèques natives. */
	private const val kLibraryName = "libstockfish.so"

	/** Mémoire des positions (Mo) : largement suffisante pour l'analyse d'une partie. */
	private const val kHashMb = 128

	/**
	 * Retourne le binaire du moteur (absent sur un appareil qui n'est pas ARM 64 bits).
	 */
	private fun binary(inContext: Context): File = File(inContext.applicationInfo.nativeLibraryDir, kLibraryName)

	/**
	 * Indique si le moteur est installé sur cet appareil.
	 */
	fun isAvailable(inContext: Context): Boolean = binary(inContext).exists()

	/**
	 * Retourne le nombre de fils de calcul du moteur : tous les cœurs du processeur sauf un.
	 */
	fun threads(): Int = (Runtime.getRuntime().availableProcessors() - 1).coerceAtLeast(1)

	/**
	 * Retourne le nombre de fils de calcul en arrière-plan : la moitié des cœurs (puzzles fluides,
	 * téléphone moins chaud).
	 */
	fun backgroundThreads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)

	/**
	 * Lance Stockfish.
	 *
	 * @throws EngineException si le moteur est absent (appareil non ARM 64 bits) ou ne démarre pas.
	 */
	suspend fun start(inContext: Context): UciEngine {
		val vBinary = binary(inContext)
		if (!vBinary.exists()) {
			throw EngineException("Stockfish n'est pas disponible sur cet appareil (processeur ARM 64 bits requis)")
		}
		val vOptions = mapOf("Threads" to threads().toString(), "Hash" to kHashMb.toString())
		return UciEngine.start(listOf(vBinary.absolutePath), vOptions, inContext.cacheDir)
	}
}
