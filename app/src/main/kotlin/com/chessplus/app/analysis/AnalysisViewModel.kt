package com.chessplus.app.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chessplus.analysis.chesscom.ChessComException
import com.chessplus.analysis.engine.Engine
import com.chessplus.analysis.engine.EngineException
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.review.GameAnalyzer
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
 * ou analyse la partie confiée par l'onglet Analyse (téléchargée de nouveau après la mort du
 * processus), position par position avec la vitesse des réglages, puis l'enregistre. Le moteur est
 * arrêté quand l'écran est quitté.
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

	/** Chargement ou analyse en cours. */
	private var job: Job? = null

	/** Moteur, lancé à la première analyse. */
	private var engine: Engine? = null

	init {
		load()
		viewModelScope.launch {
			container.analysisRepository().observeSolved(gameId).collect { vSolved -> mutableState.update { it.copy(solved = vSolved) } }
		}
		viewModelScope.launch {
			container.settingsStore.settings.collect { vSettings -> mutableState.update { it.copy(username = vSettings.chessComUsername) } }
		}
	}

	/**
	 * Charge la partie : depuis la base si elle est déjà analysée (sans relancer le moteur), sinon
	 * depuis l'onglet Analyse ou Chess.com, puis l'analyse.
	 */
	fun load() {
		job?.cancel()
		mutableState.update { it.copy(loadError = null) }
		job = viewModelScope.launch {
			val vSaved = container.analysisRepository().load(gameId)
			if (vSaved != null && vSaved.analysis.size == vSaved.game.moves.size + 1) {
				mutableState.update { it.copy(game = vSaved.game, analysis = vSaved.analysis, flipped = isUserBlack(vSaved.game)) }
				val vReview = withContext(Dispatchers.Default) { GameReviewer(container.openingBook()).review(vSaved.game, vSaved.analysis) }
				mutableState.update { it.copy(review = vReview) }
				return@launch
			}
			val vGame = container.takePendingGame(gameId) ?: try {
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
	 * Analyse la partie ouverte avec la vitesse des réglages, puis l'enregistre avec son bilan.
	 */
	fun analyze() {
		val vGame = mutableState.value.game ?: return
		job?.cancel()
		mutableState.update { it.copy(analyzing = true, analysis = emptyList(), review = null, engineError = null) }
		// Livre d'ouvertures chargé pendant l'analyse, pour être prêt au moment du bilan.
		viewModelScope.launch { container.openingBook() }
		val vSpeed = container.settingsStore.settings.value.analysisSpeed
		job = viewModelScope.launch {
			try {
				val vEngine = engine ?: container.startEngine().also { engine = it }
				GameAnalyzer(vEngine).analyze(vGame, vSpeed.depth, GameAnalyzer.kDefaultLineCount, vSpeed.maxTimeMs).collect { vPosition ->
					mutableState.update { it.copy(analysis = it.analysis + vPosition) }
				}
				val vAnalysis = mutableState.value.analysis
				val vReview = withContext(Dispatchers.Default) { GameReviewer(container.openingBook()).review(vGame, vAnalysis) }
				mutableState.update { it.copy(analyzing = false, review = vReview) }
				container.analysisRepository().save(vGame, vAnalysis, vReview, System.currentTimeMillis())
			} catch (_: EngineException) {
				mutableState.update { it.copy(analyzing = false, engineError = if (container.engineAvailable()) EngineError.Failed else EngineError.Unavailable) }
				engine?.close()
				engine = null
			}
		}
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
	 * Arrête l'analyse et le moteur quand l'écran est définitivement quitté.
	 */
	override fun onCleared() {
		job?.cancel()
		engine?.close()
		engine = null
	}

	companion object {
		/**
		 * Retourne la fabrique du ViewModel.
		 */
		fun factory(inContainer: AppContainer, inGameId: Long, inKind: GameKind?): ViewModelProvider.Factory =
			viewModelFactory { initializer { AnalysisViewModel(inContainer, inGameId, inKind) } }
	}
}
