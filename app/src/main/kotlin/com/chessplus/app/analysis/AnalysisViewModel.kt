package com.chessplus.app.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chessplus.analysis.chesscom.ChessComException
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.review.AnalysisPass
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.app.AppContainer
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.chesscom.GameReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Erreur du moteur, affichée dans la barre du bas de l'écran d'analyse.
 */
enum class EngineError {
	/** Moteur absent : appareil qui n'est pas ARM 64 bits. */
	Unavailable,

	/** Le moteur ne démarre pas ou s'est arrêté. */
	Failed,
}

/**
 * État de l'écran d'analyse.
 *
 * @property game partie ouverte, ou null pendant son chargement.
 * @property loadError erreur du téléchargement de la partie (reprise après la mort du processus), ou null.
 * @property analysis analyses déjà calculées, indexées par nombre de demi-coups joués.
 * @property analyzing vrai pendant l'analyse.
 * @property engineError erreur du moteur, ou null.
 * @property review bilan de la partie une fois l'analyse terminée, ou null.
 * @property selectedPly position affichée : nombre de demi-coups joués (0 : position de départ).
 * @property flipped vrai si l'échiquier est vu du côté des noirs.
 * @property pass passe de l'analyse en cours (rapide, puis affinage), ou null.
 * @property refined positions déjà affinées par la passe normale.
 * @property refineTotal positions à affiner (hors positions de la théorie), connu après la passe rapide.
 * @property provisional vrai tant que le bilan vient de la passe rapide (affinage en cours ou interrompu).
 * @property username pseudo Chess.com des réglages (camp du joueur pour « Réessayer tes erreurs »).
 * @property solved coups fautifs de la partie déjà retrouvés dans le mode « Mes erreurs ».
 */
data class AnalysisUiState(
	val game: Game? = null,
	val loadError: ChessComException? = null,
	val analysis: List<PositionAnalysis> = emptyList(),
	val analyzing: Boolean = false,
	val engineError: EngineError? = null,
	val review: GameReview? = null,
	val selectedPly: Int = 0,
	val flipped: Boolean = false,
	val pass: AnalysisPass? = null,
	val refined: Int = 0,
	val refineTotal: Int = 0,
	val provisional: Boolean = false,
	val username: String = "",
	val solved: Set<Int> = emptySet(),
) {
	/** Nombre de positions à analyser (départ + une par coup), 0 sans partie. */
	val positionCount: Int
		get() = game?.let { it.moves.size + 1 } ?: 0

	/** Vrai si toutes les positions de la partie sont analysées. */
	val analysisComplete: Boolean
		get() = positionCount > 0 && analysis.size == positionCount
}

/**
 * ViewModel de l'écran d'analyse d'une partie (repris d'AnalyzePlus) : relit une partie déjà analysée,
 * ou confie à la file d'analyse de l'application la partie choisie dans l'onglet Analyse (téléchargée
 * de nouveau après la mort du processus) et suit son avancement. L'analyse continue quand l'écran
 * est quitté ; la partie est relue depuis la base une fois enregistrée.
 *
 * @property container dépendances de l'application.
 * @property gameId identifiant Chess.com de la partie.
 * @property kind type de la partie (pour la télécharger de nouveau), ou null.
 */
class AnalysisViewModel(private val container: AppContainer, private val gameId: Long, private val kind: GameKind?) : ViewModel() {
	/** État publié. */
	private val mutableState = MutableStateFlow(AnalysisUiState())

	/** État de l'écran. */
	val state: StateFlow<AnalysisUiState> = mutableState.asStateFlow()

	/** File d'analyse de l'application. */
	private val queue = container.analysisQueue

	/** Chargement en cours. */
	private var job: Job? = null

	/** Vrai si l'écran attend l'analyse de sa partie par la file. */
	private var tracking = false

	init {
		load()
		viewModelScope.launch { queue.state.collect(::follow) }
		viewModelScope.launch {
			container.analysisRepository().observeSolved(gameId).collect { vSolved -> mutableState.update { it.copy(solved = vSolved) } }
		}
		viewModelScope.launch {
			container.settingsStore.settings.collect { vSettings -> mutableState.update { it.copy(username = vSettings.chessComUsername) } }
		}
	}

	/**
	 * Charge la partie : depuis la base si elle est déjà analysée (sans relancer le moteur), sinon
	 * depuis la file, l'onglet Analyse ou Chess.com, puis la confie à la file.
	 */
	fun load() {
		job?.cancel()
		mutableState.update { it.copy(loadError = null) }
		job = viewModelScope.launch {
			if (showSaved()) return@launch
			val vQueued = queue.state.value.let { vState -> vState.current?.game?.takeIf { it.id == gameId } ?: vState.pending.firstOrNull { it.id == gameId } }
			val vGame = vQueued ?: container.takePendingGame(gameId) ?: try {
				container.chessComClient.fetchGame(GameReference(gameId, kind))
			} catch (vError: ChessComException) {
				mutableState.update { it.copy(loadError = vError) }
				return@launch
			}
			mutableState.update { it.copy(game = vGame, flipped = isUserBlack(vGame)) }
			analyze()
		}
	}

	/**
	 * Affiche la partie enregistrée si son analyse est complète, et retourne vrai dans ce cas.
	 */
	private suspend fun showSaved(): Boolean {
		val vSaved = container.analysisRepository().load(gameId)
		if (vSaved == null || vSaved.analysis.size != vSaved.game.moves.size + 1) return false
		val vFirst = mutableState.value.game == null
		mutableState.update {
			it.copy(
				game = vSaved.game,
				analysis = vSaved.analysis,
				analyzing = false,
				pass = null,
				provisional = false,
				engineError = null,
				flipped = if (vFirst) isUserBlack(vSaved.game) else it.flipped,
			)
		}
		val vReview = withContext(Dispatchers.Default) { GameReviewer(container.openingBook()).review(vSaved.game, vSaved.analysis) }
		mutableState.update { it.copy(review = vReview) }
		return true
	}

	/**
	 * Confie la partie ouverte à la file d'analyse, en tête (deux passes : bilan provisoire, puis
	 * affinage ; enregistrement une fois l'affinage terminé).
	 */
	fun analyze() {
		val vGame = mutableState.value.game ?: return
		tracking = true
		mutableState.update {
			it.copy(analyzing = true, analysis = emptyList(), review = null, engineError = null, pass = AnalysisPass.Quick, refined = 0, refineTotal = 0, provisional = false)
		}
		queue.focus(gameId)
		queue.enqueue(vGame, inFront = true)
	}

	/**
	 * Recopie l'avancement de la partie depuis la file : progression pendant l'analyse, relecture de la
	 * base une fois enregistrée, erreur du moteur, ou analyse arrêtée (bilan provisoire gardé).
	 */
	private fun follow(inQueue: AnalysisQueueState) {
		if (!tracking) return
		val vCurrent = inQueue.current?.takeIf { it.game.id == gameId }
		when {
			vCurrent != null -> mutableState.update {
				val vRefining = vCurrent.pass == AnalysisPass.Refine
				it.copy(
					analyzing = true,
					analysis = vCurrent.analysis,
					review = vCurrent.review,
					pass = vCurrent.pass,
					refined = if (vRefining) vCurrent.done else 0,
					refineTotal = if (vRefining) vCurrent.total else 0,
					provisional = vCurrent.review != null,
					engineError = null,
				)
			}
			inQueue.pending.any { it.id == gameId } -> mutableState.update { it.copy(analyzing = true, pass = AnalysisPass.Quick, engineError = null) }
			inQueue.lastSavedId == gameId -> {
				tracking = false
				viewModelScope.launch { showSaved() }
			}
			else -> {
				tracking = false
				mutableState.update { it.copy(analyzing = false, pass = null, engineError = inQueue.error) }
			}
		}
	}

	/**
	 * Appelé quand l'écran s'affiche : la partie reprend la tête de la file et toute la puissance du moteur.
	 */
	fun onShown() {
		queue.focus(gameId)
		val vGame = mutableState.value.game ?: return
		if (queue.state.value.pending.any { it.id == gameId }) queue.enqueue(vGame, inFront = true)
	}

	/**
	 * Appelé quand l'écran est quitté : l'analyse continue en arrière-plan, sur la moitié des cœurs.
	 */
	fun onHidden() {
		queue.unfocus(gameId)
	}

	/**
	 * Affiche une position de la partie (nombre de demi-coups joués, ramené entre 0 et le nombre de coups).
	 */
	fun selectPly(inPly: Int) {
		mutableState.update { vState -> vState.copy(selectedPly = inPly.coerceIn(0, vState.game?.moves?.size ?: 0)) }
	}

	/**
	 * Retourne l'échiquier.
	 */
	fun flip() {
		mutableState.update { it.copy(flipped = !it.flipped) }
	}

	/**
	 * Indique si le joueur des réglages a les noirs dans une partie.
	 */
	private fun isUserBlack(inGame: Game): Boolean {
		val vUsername = container.settingsStore.settings.value.chessComUsername.trim()
		return vUsername.isNotEmpty() && inGame.black.name.equals(vUsername, ignoreCase = true)
	}

	/**
	 * Écran définitivement quitté : l'analyse continue dans la file, en arrière-plan.
	 */
	override fun onCleared() {
		queue.unfocus(gameId)
	}

	companion object {
		/**
		 * Retourne la fabrique du ViewModel.
		 */
		fun factory(inContainer: AppContainer, inGameId: Long, inKind: GameKind?): ViewModelProvider.Factory =
			viewModelFactory { initializer { AnalysisViewModel(inContainer, inGameId, inKind) } }
	}
}
