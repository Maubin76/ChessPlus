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
import com.chessplus.analysis.review.AnalysisPass
import com.chessplus.analysis.review.GameAnalyzer
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.OpeningBook
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.app.AppContainer
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.chesscom.GameReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
	 * Analyse la partie ouverte en deux passes : une passe rapide, qui donne un bilan provisoire, puis la
	 * passe normale (vitesse des réglages), qui affine chaque position hors de la théorie et met le bilan à
	 * jour régulièrement ; la partie est enregistrée une fois l'affinage terminé.
	 */
	fun analyze() {
		val vGame = mutableState.value.game ?: return
		job?.cancel()
		mutableState.update {
			it.copy(analyzing = true, analysis = emptyList(), review = null, engineError = null, pass = AnalysisPass.Quick, refined = 0, refineTotal = 0, provisional = false)
		}
		// Livre d'ouvertures chargé pendant la passe rapide : il désigne les positions à ne pas affiner.
		val vBook = viewModelScope.async { container.openingBook() }
		val vSpeed = container.settingsStore.settings.value.analysisSpeed
		val vCount = vGame.moves.size + 1
		job = viewModelScope.launch {
			try {
				val vEngine = engine ?: container.startEngine().also { engine = it }
				var vSinceReview = 0
				val vSkip: suspend () -> Set<Int> = {
					vBook.await().lightPositions(vGame).also { vLight -> mutableState.update { it.copy(refineTotal = vCount - vLight.size) } }
				}
				GameAnalyzer(vEngine).analyzeInTwoPasses(vGame, vSpeed.depth, vSpeed.maxTimeMs, vSkip).collect { vUpdate ->
					when (vUpdate.pass) {
						AnalysisPass.Quick -> {
							mutableState.update { it.copy(analysis = it.analysis + vUpdate.position) }
							if (mutableState.value.analysis.size == vCount) {
								val vReview = review(vGame, mutableState.value.analysis, vBook.await())
								mutableState.update { it.copy(review = vReview, provisional = true, pass = AnalysisPass.Refine) }
							}
						}
						AnalysisPass.Refine -> {
							mutableState.update { vState ->
								vState.copy(analysis = vState.analysis.toMutableList().also { it[vUpdate.position.ply] = vUpdate.position }, refined = vState.refined + 1)
							}
							vSinceReview++
							if (vSinceReview >= kReviewEvery) {
								vSinceReview = 0
								val vReview = review(vGame, mutableState.value.analysis, vBook.await())
								mutableState.update { it.copy(review = vReview) }
							}
						}
					}
				}
				val vAnalysis = mutableState.value.analysis
				val vReview = review(vGame, vAnalysis, vBook.await())
				mutableState.update { it.copy(analyzing = false, review = vReview, pass = null, provisional = false) }
				container.analysisRepository().save(vGame, vAnalysis, vReview, System.currentTimeMillis())
			} catch (_: EngineException) {
				mutableState.update { it.copy(analyzing = false, pass = null, engineError = if (container.engineAvailable()) EngineError.Failed else EngineError.Unavailable) }
				engine?.close()
				engine = null
			}
		}
	}

	/**
	 * Établit le bilan d'une analyse complète, hors du fil principal.
	 */
	private suspend fun review(inGame: Game, inAnalysis: List<PositionAnalysis>, inBook: OpeningBook): GameReview =
		withContext(Dispatchers.Default) { GameReviewer(inBook).review(inGame, inAnalysis) }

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
		/** Positions affinées entre deux mises à jour du bilan provisoire. */
		private const val kReviewEvery = 8

		/**
		 * Retourne la fabrique du ViewModel.
		 */
		fun factory(inContainer: AppContainer, inGameId: Long, inKind: GameKind?): ViewModelProvider.Factory =
			viewModelFactory { initializer { AnalysisViewModel(inContainer, inGameId, inKind) } }
	}
}
