package com.chessplus.app.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chessplus.analysis.chesscom.ArchiveGame
import com.chessplus.analysis.chesscom.ChessComException
import com.chessplus.app.AppContainer
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.chesscom.GameReference
import com.chessplus.data.analysis.AnalyzedGameSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Erreur affichée dans l'onglet Analyse.
 */
sealed interface AnalysisHomeError {
	/** Le texte saisi ou partagé n'est pas un lien ni un numéro de partie. */
	data object InvalidLink : AnalysisHomeError

	/** La partie a été téléchargée mais ses coups ne peuvent pas être lus. */
	data object UnreadableGame : AnalysisHomeError

	/**
	 * Erreur de Chess.com.
	 *
	 * @property error erreur reçue.
	 */
	data class ChessCom(val error: ChessComException) : AnalysisHomeError
}

/**
 * État de l'onglet Analyse.
 *
 * @property username pseudo Chess.com des réglages, vide si inconnu.
 * @property recentGames dernières parties du joueur, les plus récentes d'abord.
 * @property recentLoading vrai pendant le chargement des dernières parties.
 * @property recentError erreur du chargement ou de l'ouverture d'une des dernières parties, ou null.
 * @property input lien ou numéro de partie saisi.
 * @property loading vrai pendant le téléchargement de la partie saisie.
 * @property linkError erreur de la partie saisie, ou null.
 * @property analyzed parties déjà analysées, les plus récentes d'abord.
 * @property queue état de la file d'analyse en arrière-plan.
 */
data class AnalysisHomeUiState(
	val username: String = "",
	val recentGames: List<ArchiveGame> = emptyList(),
	val recentLoading: Boolean = false,
	val recentError: AnalysisHomeError? = null,
	val input: String = "",
	val loading: Boolean = false,
	val linkError: AnalysisHomeError? = null,
	val analyzed: List<AnalyzedGameSummary> = emptyList(),
	val queue: AnalysisQueueState = AnalysisQueueState(),
) {
	/** Dernières parties ni analysées ni dans la file (« Tout analyser »). */
	val toAnalyze: List<ArchiveGame>
		get() {
			val vAnalyzed = analyzed.map { it.id }.toSet()
			return recentGames.filter { it.id !in vAnalyzed && !queue.contains(it.id) }
		}
}

/**
 * Type d'une partie d'après son lien (« …/game/live/… », « …/game/daily/… »), ou null.
 */
fun gameKindOf(inUrl: String): GameKind? = GameKind.entries.firstOrNull { inUrl.contains("/${it.path}/") }

/**
 * ViewModel de l'onglet Analyse (accueil d'AnalyzePlus) : dernières parties du joueur, autre partie
 * par lien ou numéro, parties déjà analysées, file d'analyse en arrière-plan.
 *
 * @property container dépendances de l'application.
 */
class AnalysisHomeViewModel(private val container: AppContainer) : ViewModel() {
	/** État publié. */
	private val mutableState = MutableStateFlow(AnalysisHomeUiState())

	/** État de l'écran. */
	val state: StateFlow<AnalysisHomeUiState> = mutableState.asStateFlow()

	/** Chargement des dernières parties en cours, annulé si le pseudo change. */
	private var recentJob: Job? = null

	init {
		// Dernières parties rechargées à l'ouverture et quand le pseudo change.
		viewModelScope.launch {
			container.settingsStore.settings.map { it.chessComUsername.trim() }.distinctUntilChanged().collect { vName ->
				mutableState.update { it.copy(username = vName) }
				refreshRecent()
			}
		}
		viewModelScope.launch {
			container.analysisRepository().observeSummaries().collect { vGames -> mutableState.update { it.copy(analyzed = vGames) } }
		}
		viewModelScope.launch {
			container.analysisQueue.state.collect { vQueue -> mutableState.update { it.copy(queue = vQueue) } }
		}
		// Texte partagé par une autre application qui n'est pas un lien de partie.
		viewModelScope.launch {
			container.sharedAnalysisText.filterNotNull().collect { vText ->
				container.sharedAnalysisText.value = null
				mutableState.update { it.copy(input = vText.trim(), linkError = AnalysisHomeError.InvalidLink) }
			}
		}
	}

	/**
	 * Recharge les dernières parties du joueur des réglages (liste vide sans pseudo).
	 */
	fun refreshRecent() {
		val vUsername = mutableState.value.username
		recentJob?.cancel()
		if (vUsername.isEmpty()) {
			mutableState.update { it.copy(recentGames = emptyList(), recentLoading = false, recentError = null) }
			return
		}
		mutableState.update { it.copy(recentLoading = true, recentError = null) }
		recentJob = viewModelScope.launch {
			try {
				val vGames = container.chessComClient.fetchRecentGames(vUsername)
				mutableState.update { it.copy(recentGames = vGames, recentLoading = false) }
			} catch (vError: ChessComException) {
				mutableState.update { it.copy(recentGames = emptyList(), recentLoading = false, recentError = AnalysisHomeError.ChessCom(vError)) }
			}
		}
	}

	/**
	 * Enregistre le pseudo Chess.com (carte du premier lancement).
	 */
	fun saveUsername(inName: String) {
		if (inName.isNotBlank()) {
			container.settingsStore.update { it.copy(chessComUsername = inName.trim()) }
		}
	}

	/**
	 * Met à jour la saisie.
	 */
	fun onInputChange(inText: String) {
		mutableState.update { it.copy(input = inText, linkError = null) }
	}

	/**
	 * Ouvre la partie désignée par la saisie : directement si elle est déjà analysée, sinon après
	 * l'avoir téléchargée ; [inOnOpen] reçoit son identifiant et son type.
	 */
	fun load(inOnOpen: (Long, GameKind?) -> Unit) {
		val vReference = GameReference.parse(mutableState.value.input)
		if (vReference == null) {
			mutableState.update { it.copy(linkError = AnalysisHomeError.InvalidLink) }
			return
		}
		mutableState.value.analyzed.firstOrNull { it.id == vReference.id }?.let {
			mutableState.update { vState -> vState.copy(input = "") }
			inOnOpen(it.id, gameKindOf(it.url))
			return
		}
		mutableState.update { it.copy(loading = true, linkError = null) }
		viewModelScope.launch {
			try {
				val vGame = container.chessComClient.fetchGame(vReference)
				container.putPendingGame(vGame)
				mutableState.update { it.copy(loading = false, input = "") }
				inOnOpen(vGame.id, gameKindOf(vGame.url))
			} catch (vError: ChessComException) {
				mutableState.update { it.copy(loading = false, linkError = AnalysisHomeError.ChessCom(vError)) }
			}
		}
	}

	/**
	 * Ouvre une des dernières parties du joueur : directement si elle est déjà analysée, sinon ses
	 * coups sont rejoués et elle est confiée à l'écran d'analyse.
	 */
	fun openRecent(inGame: ArchiveGame, inOnOpen: (Long, GameKind?) -> Unit) {
		if (mutableState.value.analyzed.none { it.id == inGame.id }) {
			val vGame = try {
				inGame.toGame()
			} catch (_: IllegalArgumentException) {
				mutableState.update { it.copy(recentError = AnalysisHomeError.UnreadableGame) }
				return
			}
			container.putPendingGame(vGame)
		}
		inOnOpen(inGame.id, gameKindOf(inGame.url))
	}

	/**
	 * Ajoute une des dernières parties à la file d'analyse en arrière-plan.
	 */
	fun enqueue(inGame: ArchiveGame) {
		val vGame = try {
			inGame.toGame()
		} catch (_: IllegalArgumentException) {
			mutableState.update { it.copy(recentError = AnalysisHomeError.UnreadableGame) }
			return
		}
		container.analysisQueue.enqueue(vGame)
	}

	/**
	 * Ajoute à la file toutes les dernières parties qui ne sont pas encore analysées.
	 */
	fun enqueueAll() {
		mutableState.value.toAnalyze.forEach(::enqueue)
	}

	/**
	 * Retire une partie en attente de la file.
	 */
	fun dequeue(inGameId: Long) {
		container.analysisQueue.remove(inGameId)
	}

	/**
	 * Arrête la file d'analyse.
	 */
	fun stopQueue() {
		container.analysisQueue.stop()
	}

	/**
	 * Referme le message d'erreur du moteur.
	 */
	fun clearQueueError() {
		container.analysisQueue.clearError()
	}

	companion object {
		/**
		 * Retourne la fabrique du ViewModel.
		 */
		fun factory(inContainer: AppContainer): ViewModelProvider.Factory = viewModelFactory { initializer { AnalysisHomeViewModel(inContainer) } }
	}
}
