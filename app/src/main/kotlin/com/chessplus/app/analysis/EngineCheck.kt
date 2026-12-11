package com.chessplus.app.analysis

import android.content.Context
import com.chessplus.analysis.engine.EngineException
import com.chessplus.core.model.Move
import com.chessplus.core.rules.ChessRules
import com.chessplus.core.rules.kStandardFen
import com.chessplus.core.rules.san
import kotlin.time.TimeSource

/** Profondeur de l'essai du moteur : celle de la vitesse d'analyse « Normal » d'AnalyzePlus. */
private const val kCheckDepth = 20

/** Durée maximale de l'essai du moteur (millisecondes). */
private const val kCheckMaxTimeMs = 15_000L

/**
 * État de l'essai du moteur, affiché dans les réglages (« À propos »).
 */
sealed interface EngineCheckUi {
	/** Pas encore essayé. */
	data object Idle : EngineCheckUi

	/** Analyse en cours. */
	data object Running : EngineCheckUi

	/** Moteur absent : appareil qui n'est pas ARM 64 bits (émulateur x86_64, par exemple). */
	data object Unavailable : EngineCheckUi

	/** Le moteur n'a pas démarré ou ne répond plus. */
	data object Failed : EngineCheckUi

	/**
	 * Analyse terminée.
	 *
	 * @property depth profondeur atteinte.
	 * @property durationMs durée de l'analyse (millisecondes).
	 * @property bestMove meilleur coup, en notation algébrique française.
	 * @property threads nombre de fils de calcul du moteur.
	 */
	data class Done(val depth: Int, val durationMs: Long, val bestMove: String, val threads: Int) : EngineCheckUi
}

/**
 * Essaie le moteur : le lance et analyse la position de départ à la profondeur 20, en mesurant la
 * durée de l'analyse. Annulée (écran quitté), l'analyse est arrêtée et le moteur fermé.
 */
suspend fun checkEngine(inContext: Context, inRules: ChessRules): EngineCheckUi {
	if (!Stockfish.isAvailable(inContext)) {
		return EngineCheckUi.Unavailable
	}
	return try {
		Stockfish.start(inContext).use { vEngine ->
			vEngine.newGame()
			val vStart = TimeSource.Monotonic.markNow()
			val vResult = vEngine.analyze(kStandardFen, emptyList(), kCheckDepth, 1, kCheckMaxTimeMs)
			val vDuration = vStart.elapsedNow().inWholeMilliseconds
			val vBest = vResult.bestMove?.let { inRules.positionFromFen(kStandardFen).san(Move.fromUci(it)) } ?: "–"
			EngineCheckUi.Done(vResult.lines.firstOrNull()?.depth ?: 0, vDuration, vBest, Stockfish.threads())
		}
	} catch (_: EngineException) {
		EngineCheckUi.Failed
	}
}
