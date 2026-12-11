package com.chessplus.app.analysis

import com.chessplus.analysis.engine.Engine
import com.chessplus.analysis.engine.EngineException
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.review.AnalysisPass
import com.chessplus.analysis.review.AnalysisSpeed
import com.chessplus.analysis.review.GameAnalyzer
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.OpeningBook
import com.chessplus.analysis.review.PositionAnalysis
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Analyse en cours dans la file.
 *
 * @property game partie analysée.
 * @property pass passe en cours (rapide, puis affinage).
 * @property done positions faites dans la passe en cours.
 * @property total positions de la passe en cours (toutes en passe rapide, hors théorie à l'affinage).
 * @property analysis analyses déjà calculées, indexées par nombre de demi-coups joués.
 * @property review bilan provisoire (après la passe rapide), ou null.
 */
data class QueueProgress(
	val game: Game,
	val pass: AnalysisPass,
	val done: Int,
	val total: Int,
	val analysis: List<PositionAnalysis>,
	val review: GameReview?,
) {
	/** Avancement de la partie, de 0 à 1 (la passe rapide compte pour un dixième). */
	val fraction: Float
		get() {
			val vPass = if (total == 0) 0f else done.toFloat() / total
			return if (pass == AnalysisPass.Quick) vPass * kQuickShare else kQuickShare + vPass * (1 - kQuickShare)
		}

	companion object {
		/** Part de la passe rapide dans l'avancement d'une partie. */
		private const val kQuickShare = 0.1f
	}
}

/**
 * État de la file d'analyse.
 *
 * @property pending parties en attente, dans l'ordre.
 * @property current partie en cours d'analyse, ou null.
 * @property batchDone parties terminées dans la série en cours (depuis que la file s'est remplie).
 * @property batchTotal parties demandées dans la série en cours (terminées, en cours et en attente).
 * @property error erreur du moteur qui a arrêté la file, ou null.
 * @property lastSavedId dernière partie analysée et enregistrée, ou null.
 */
data class AnalysisQueueState(
	val pending: List<Game> = emptyList(),
	val current: QueueProgress? = null,
	val batchDone: Int = 0,
	val batchTotal: Int = 0,
	val error: EngineError? = null,
	val lastSavedId: Long? = null,
) {
	/** Vrai si une partie est en cours ou en attente. */
	val active: Boolean
		get() = current != null || pending.isNotEmpty()

	/** Avancement de la série, de 0 à 1. */
	val fraction: Float
		get() = if (batchTotal == 0) 0f else ((batchDone + (current?.fraction ?: 0f)) / batchTotal).coerceIn(0f, 1f)

	/**
	 * Indique si une partie est en cours ou en attente.
	 */
	fun contains(inGameId: Long): Boolean = current?.game?.id == inGameId || pending.any { it.id == inGameId }
}

/**
 * Dépendances de la file d'analyse (moteur, livre, enregistrement, service Android), remplacées
 * dans les tests.
 */
interface AnalysisQueueHost {
	/** Vitesse d'analyse des réglages. */
	val speed: AnalysisSpeed

	/** Fils de calcul quand la partie analysée est affichée (tous les cœurs sauf un). */
	val fullThreads: Int

	/** Fils de calcul en arrière-plan (la moitié des cœurs). */
	val backgroundThreads: Int

	/**
	 * Lance le moteur.
	 *
	 * @throws EngineException s'il est absent ou ne démarre pas.
	 */
	suspend fun startEngine(): Engine

	/**
	 * Indique si le moteur est installé sur l'appareil.
	 */
	fun engineAvailable(): Boolean

	/**
	 * Retourne le livre d'ouvertures.
	 */
	suspend fun openingBook(): OpeningBook

	/**
	 * Enregistre une partie analysée et son bilan.
	 */
	suspend fun save(inGame: Game, inAnalysis: List<PositionAnalysis>, inReview: GameReview)

	/**
	 * Appelé quand la file reçoit du travail (démarrage du service Android).
	 */
	fun onActive()

	/**
	 * Appelé quand la file se vide après avoir analysé [inCount] parties, dont au moins une qui n'était
	 * pas affichée à la fin de son analyse (notification « Analyses terminées ») ; [inQuiet] vaut vrai si
	 * toutes les parties de la série venaient de l'analyse automatique (notification silencieuse).
	 */
	fun onBatchDone(inCount: Int, inQuiet: Boolean)
}

/**
 * File d'analyse des parties, unique pour l'application : un seul Stockfish analyse les parties
 * l'une après l'autre (deux passes, théorie allégée), y compris quand l'écran d'analyse est quitté.
 * La partie affichée passe en tête de file (celle en cours est reprise juste après) et profite de
 * tous les cœurs sauf un ; les autres tournent sur la moitié des cœurs.
 *
 * @property scope portée de l'application (le travail survit aux écrans).
 * @property host dépendances.
 */
class AnalysisQueue(private val scope: CoroutineScope, private val host: AnalysisQueueHost) {
	/** État publié. */
	private val mutableState = MutableStateFlow(AnalysisQueueState())

	/** État de la file. */
	val state: StateFlow<AnalysisQueueState> = mutableState.asStateFlow()

	/** Boucle de travail, ou null au repos. */
	private var worker: Job? = null

	/** Analyse de la partie en cours (annulée pour céder la place à la partie affichée). */
	private var currentJob: Job? = null

	/** Moteur, lancé à la première partie et arrêté quand la file se vide. */
	private var engine: Engine? = null

	/** Fils de calcul actuellement réglés, 0 si aucun réglage. */
	private var engineThreads = 0

	/** Partie affichée dans l'écran d'analyse, ou null. */
	@Volatile
	private var focused: Long? = null

	/** Parties terminées dans la série alors qu'elles n'étaient pas affichées. */
	private var unfocusedDone = 0

	/** Vrai si la série en cours contient une partie demandée par le joueur (pas seulement l'analyse automatique). */
	private var loudInBatch = false

	/** Vrai si la partie en cours a été interrompue par [enqueue] pour être reprise ensuite. */
	@Volatile
	private var preempted = false

	/**
	 * Ajoute une partie à la file, sans effet si elle y est déjà. En tête ([inFront], partie affichée),
	 * elle passe devant les autres ; si une autre partie est en cours, celle-ci est interrompue et reprise juste après.
	 * [inQuiet] marque une partie de l'analyse automatique (fin de série annoncée sans bruit).
	 */
	@Synchronized
	fun enqueue(inGame: Game, inFront: Boolean = false, inQuiet: Boolean = false) {
		if (!inQuiet) loudInBatch = true
		val vState = mutableState.value
		if (vState.current?.game?.id == inGame.id) return
		val vQueued = vState.pending.any { it.id == inGame.id }
		if (vQueued && !inFront) return
		val vOthers = vState.pending.filter { it.id != inGame.id }
		val vCurrent = vState.current
		val vPending = when {
			!inFront -> vOthers + inGame
			vCurrent != null -> listOf(inGame, vCurrent.game) + vOthers
			else -> listOf(inGame) + vOthers
		}
		mutableState.update { it.copy(pending = vPending, batchTotal = it.batchTotal + if (vQueued) 0 else 1, error = null) }
		if (inFront && vCurrent != null) {
			preempted = true
			currentJob?.cancel()
		}
		host.onActive()
		ensureWorker()
	}

	/**
	 * Retire une partie en attente de la file.
	 */
	@Synchronized
	fun remove(inGameId: Long) {
		mutableState.update { vState ->
			if (vState.pending.none { it.id == inGameId }) vState else vState.copy(pending = vState.pending.filter { it.id != inGameId }, batchTotal = vState.batchTotal - 1)
		}
	}

	/**
	 * Arrête la file : partie en cours abandonnée, parties en attente retirées.
	 */
	@Synchronized
	fun stop() {
		mutableState.update { it.copy(pending = emptyList(), batchTotal = it.batchDone + if (it.current != null) 1 else 0) }
		preempted = false
		currentJob?.cancel()
	}

	/**
	 * Efface l'erreur du moteur (message refermé).
	 */
	fun clearError() {
		mutableState.update { it.copy(error = null) }
	}

	/**
	 * Indique la partie affichée dans l'écran d'analyse : pleine puissance pour elle, pas de notification
	 * de fin si elle est la seule analysée.
	 */
	fun focus(inGameId: Long) {
		focused = inGameId
	}

	/**
	 * Indique que la partie n'est plus affichée (sans effet si une autre partie l'est désormais).
	 */
	fun unfocus(inGameId: Long) {
		if (focused == inGameId) focused = null
	}

	/**
	 * Démarre la boucle de travail si elle est au repos (appelé sous le verrou de la file).
	 */
	private fun ensureWorker() {
		if (worker != null) return
		worker = scope.launch {
			while (true) {
				val vGame = takeNext() ?: break
				val vJob = launch { analyzeOne(vGame) }
				currentJob = vJob
				vJob.join()
				finishCurrent(vGame, vJob.isCancelled)
			}
		}
	}

	/**
	 * Retire la prochaine partie de la file et en fait la partie en cours ; si la file est vide, termine
	 * la série (sous le verrou, pour qu'un ajout simultané relance une nouvelle boucle) et retourne null.
	 */
	private fun takeNext(): Game? {
		var vEnd: Triple<Engine?, Int, Boolean>? = null
		val vGame = synchronized(this) {
			val vNext = mutableState.value.pending.firstOrNull()
			if (vNext == null) {
				val vQuiet = !loudInBatch
				vEnd = Triple(engine, endBatch(), vQuiet)
				engine = null
				engineThreads = 0
				worker = null
			} else {
				mutableState.update {
					it.copy(pending = it.pending.drop(1), current = QueueProgress(vNext, AnalysisPass.Quick, 0, vNext.moves.size + 1, emptyList(), null))
				}
			}
			vNext
		}
		vEnd?.let { (vEngine, vDone, vQuiet) ->
			vEngine?.close()
			if (vDone > 0) host.onBatchDone(vDone, vQuiet)
		}
		return vGame
	}

	/**
	 * Termine la partie en cours : comptée si elle est enregistrée, oubliée si elle est abandonnée,
	 * déjà remise en file si elle a cédé la place à la partie affichée.
	 */
	@Synchronized
	private fun finishCurrent(inGame: Game, inCancelled: Boolean) {
		val vSaved = !inCancelled && mutableState.value.lastSavedId == inGame.id && mutableState.value.error == null
		if (vSaved && focused != inGame.id) unfocusedDone++
		mutableState.update {
			it.copy(current = null, batchDone = it.batchDone + if (vSaved) 1 else 0, batchTotal = if (inCancelled && !preempted) it.batchTotal - 1 else it.batchTotal)
		}
		preempted = false
	}

	/**
	 * Fin de série (sous le verrou) : remet les compteurs à zéro et retourne le nombre de parties
	 * analysées à annoncer, 0 si aucune ou si toutes étaient affichées à la fin de leur analyse.
	 */
	private fun endBatch(): Int {
		val vDone = mutableState.value.batchDone
		val vAnnounce = if (unfocusedDone > 0) vDone else 0
		unfocusedDone = 0
		loudInBatch = false
		mutableState.update { it.copy(batchDone = 0, batchTotal = 0) }
		return vAnnounce
	}

	/**
	 * Analyse une partie en deux passes, publie l'avancement et le bilan provisoire, puis l'enregistre.
	 * Une erreur du moteur arrête la file.
	 */
	private suspend fun analyzeOne(inGame: Game) {
		val vCount = inGame.moves.size + 1
		try {
			val vEngine = engine ?: host.startEngine().also { engine = it; engineThreads = 0 }
			val vBook = host.openingBook()
			val vSpeed = host.speed
			var vSinceReview = 0
			val vSkip: suspend () -> Set<Int> = { vBook.lightPositions(inGame) }
			val vBefore: suspend () -> Unit = {
				val vWanted = if (focused == inGame.id) host.fullThreads else host.backgroundThreads
				if (vWanted != engineThreads) {
					vEngine.setThreads(vWanted)
					engineThreads = vWanted
				}
			}
			GameAnalyzer(vEngine).analyzeInTwoPasses(inGame, vSpeed.depth, vSpeed.maxTimeMs, vSkip, inBeforePosition = vBefore).collect { vUpdate ->
				when (vUpdate.pass) {
					AnalysisPass.Quick -> {
						updateCurrent { it.copy(analysis = it.analysis + vUpdate.position, done = it.done + 1) }
						val vProgress = mutableState.value.current ?: return@collect
						if (vProgress.analysis.size == vCount) {
							val vReview = review(inGame, vProgress.analysis, vBook)
							val vTotal = vCount - vBook.lightPositions(inGame).size
							updateCurrent { it.copy(review = vReview, pass = AnalysisPass.Refine, done = 0, total = vTotal) }
						}
					}
					AnalysisPass.Refine -> {
						updateCurrent { vProgress ->
							vProgress.copy(analysis = vProgress.analysis.toMutableList().also { it[vUpdate.position.ply] = vUpdate.position }, done = vProgress.done + 1)
						}
						vSinceReview++
						if (vSinceReview >= kReviewEvery) {
							vSinceReview = 0
							val vAnalysis = mutableState.value.current?.analysis ?: return@collect
							val vReview = review(inGame, vAnalysis, vBook)
							updateCurrent { it.copy(review = vReview) }
						}
					}
				}
			}
			val vAnalysis = mutableState.value.current?.analysis ?: return
			val vReview = review(inGame, vAnalysis, vBook)
			updateCurrent { it.copy(review = vReview) }
			host.save(inGame, vAnalysis, vReview)
			mutableState.update { it.copy(lastSavedId = inGame.id) }
		} catch (_: EngineException) {
			engine?.close()
			engine = null
			engineThreads = 0
			synchronized(this) {
				mutableState.update { it.copy(error = if (host.engineAvailable()) EngineError.Failed else EngineError.Unavailable, pending = emptyList(), batchTotal = it.batchDone + 1) }
			}
		}
	}

	/**
	 * Modifie l'avancement de la partie en cours.
	 */
	private fun updateCurrent(inTransform: (QueueProgress) -> QueueProgress) {
		mutableState.update { vState -> vState.current?.let { vState.copy(current = inTransform(it)) } ?: vState }
	}

	/**
	 * Établit le bilan d'une analyse complète, hors du fil principal.
	 */
	private suspend fun review(inGame: Game, inAnalysis: List<PositionAnalysis>, inBook: OpeningBook): GameReview =
		withContext(Dispatchers.Default) { GameReviewer(inBook).review(inGame, inAnalysis) }

	companion object {
		/** Positions affinées entre deux mises à jour du bilan provisoire. */
		private const val kReviewEvery = 8
	}
}
