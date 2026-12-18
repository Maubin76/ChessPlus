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
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.app.AppContainer
import com.chessplus.app.game.PendingPromotion
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.chesscom.GameReference
import com.chessplus.core.model.Move
import com.chessplus.core.model.PieceType
import com.chessplus.core.model.Square
import com.chessplus.core.rules.defaultChessRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
 * @property variant variante explorée sur l'échiquier, ou null : [selectedPly] désigne alors une position de la variante.
 * @property selected pièce sélectionnée pour jouer un coup de variante, ou null.
 * @property targets cases où la pièce sélectionnée peut aller.
 * @property promotion promotion en attente du choix de la pièce, ou null.
 * @property variantError vrai si le moteur n'a pas pu analyser la variante.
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
	val variant: Variant? = null,
	val selected: Square? = null,
	val targets: Set<Square> = emptySet(),
	val promotion: PendingPromotion? = null,
	val variantError: Boolean = false,
) {
	/** Nombre de positions à analyser (départ + une par coup), 0 sans partie. */
	val positionCount: Int
		get() = game?.let { it.moves.size + 1 } ?: 0

	/** Vrai si toutes les positions de la partie sont analysées. */
	val analysisComplete: Boolean
		get() = positionCount > 0 && analysis.size == positionCount

	/** Partie affichée : la variante explorée, sinon la partie. */
	val shownGame: Game?
		get() = variant?.game ?: game

	/** Analyses de la partie affichée. */
	val shownAnalysis: List<PositionAnalysis>
		get() = variant?.analysis ?: analysis

	/** Bilan de la partie affichée (coups déjà analysés de la variante), ou null. */
	val shownReview: GameReview?
		get() = if (variant != null) variant.review else review

	/** Vrai si l'échiquier accepte des coups de variante : partie entièrement analysée. */
	val canExplore: Boolean
		get() = analysisComplete
}

/**
 * Position (FEN) d'une partie après [inPly] demi-coups.
 */
fun fenAt(inGame: Game, inPly: Int): String = if (inPly == 0) inGame.initialFen else inGame.moves[inPly - 1].fenAfter

/**
 * ViewModel de l'écran d'analyse d'une partie (repris d'AnalyzePlus) : relit une partie déjà analysée,
 * ou confie à la file d'analyse de l'application la partie choisie dans l'onglet Analyse (téléchargée
 * de nouveau après la mort du processus) et suit son avancement. L'analyse continue quand l'écran
 * est quitté ; la partie est relue depuis la base une fois enregistrée. Une fois la partie analysée,
 * des coups joués sur l'échiquier ouvrent une variante, analysée position par position par un
 * moteur propre à l'écran (arrêté quand l'écran est quitté).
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

	/** Analyse de la variante en cours. */
	private var variantJob: Job? = null

	/** Moteur des variantes, lancé au premier coup de variante. */
	private var variantEngine: Engine? = null

	/** Suite du moteur en train d'être jouée depuis le commentaire. */
	private var lineJob: Job? = null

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
		stopBestLine()
		mutableState.update { vState ->
			// Dans une variante : de l'embranchement à son dernier coup.
			val vVariant = vState.variant
			val vRange = if (vVariant != null) vVariant.branchPly..vVariant.lastPly else 0..(vState.game?.moves?.size ?: 0)
			vState.copy(selectedPly = inPly.coerceIn(vRange.first, vRange.last), selected = null, targets = emptySet(), promotion = null)
		}
	}

	/**
	 * Affiche une position de la partie elle-même (liste des coups, graphique), en quittant la variante.
	 */
	fun selectGamePly(inPly: Int) {
		stopBestLine()
		leaveVariant()
		selectPly(inPly)
	}

	/**
	 * Quitte la variante et revient à la partie, à la position de l'embranchement.
	 */
	fun exitVariant() {
		stopBestLine()
		val vBranch = mutableState.value.variant?.branchPly ?: return
		leaveVariant()
		selectPly(vBranch)
	}

	/**
	 * Oublie la variante et arrête son analyse.
	 */
	private fun leaveVariant() {
		variantJob?.cancel()
		variantJob = null
		mutableState.update { it.copy(variant = null, variantError = false, selected = null, targets = emptySet(), promotion = null) }
	}

	/**
	 * Toucher une case : sélectionne une pièce du camp au trait, ou joue la pièce sélectionnée vers cette case.
	 */
	fun onSquareTap(inSquare: Square) {
		stopBestLine()
		val vState = mutableState.value
		if (!vState.canExplore) return
		val vFrom = vState.selected
		if (vFrom != null && inSquare in vState.targets) {
			attemptMove(vFrom, inSquare)
			return
		}
		select(if (inSquare != vFrom) inSquare else null)
	}

	/**
	 * Début d'un glissement : sélectionne la pièce glissée si elle est au camp au trait.
	 */
	fun onDragStart(inSquare: Square) {
		stopBestLine()
		if (mutableState.value.canExplore) select(inSquare)
	}

	/**
	 * Fin d'un glissement : joue le coup si la case d'arrivée est permise.
	 */
	fun onDrop(inFrom: Square, inTo: Square?) {
		if (inTo != null && inTo in mutableState.value.targets) attemptMove(inFrom, inTo) else select(null)
	}

	/**
	 * Termine une promotion avec la pièce choisie.
	 */
	fun onPromotionChosen(inType: PieceType) {
		val vPromotion = mutableState.value.promotion ?: return
		play(Move(vPromotion.from, vPromotion.to, inType))
	}

	/**
	 * Annule une promotion.
	 */
	fun onPromotionDismissed() {
		select(null)
	}

	/**
	 * Commentaire touché : revient à la position d'où part sa suite (avant le coup s'il est imparfait),
	 * puis joue en variante les coups de la suite du moteur, un par seconde ; touché pendant la lecture,
	 * l'arrête. La variante reste ensuite affichée (« Revenir à la partie »).
	 */
	fun playBestLine() {
		if (lineJob?.isActive == true) {
			stopBestLine()
			return
		}
		val vState = mutableState.value
		if (!vState.canExplore) return
		val vLine = Variants.bestLine(vState.shownAnalysis, vState.shownReview, vState.selectedPly) ?: return
		lineJob = viewModelScope.launch {
			// Position de départ hors de la variante affichée : retour à la partie.
			val vVariant = mutableState.value.variant
			if (vVariant != null && vLine.startPly < vVariant.branchPly) leaveVariant()
			mutableState.update { it.copy(selectedPly = vLine.startPly, selected = null, targets = emptySet(), promotion = null) }
			for (vUci in vLine.moves) {
				delay(kLineStepMs)
				// Suite du moteur illisible dans la position : lecture arrêtée là.
				try {
					play(Move.fromUci(vUci))
				} catch (_: IllegalArgumentException) {
					return@launch
				}
			}
		}
	}

	/**
	 * Arrête la lecture de la suite du moteur (la position atteinte reste affichée).
	 */
	private fun stopBestLine() {
		lineJob?.cancel()
		lineJob = null
	}

	/**
	 * Sélectionne une pièce du camp au trait (ou rien) dans la position affichée.
	 */
	private fun select(inSquare: Square?) {
		val vState = mutableState.value
		val vGame = vState.shownGame ?: return
		val vPosition = defaultChessRules().positionFromFen(fenAt(vGame, vState.selectedPly))
		val vMoves = inSquare?.let { vPosition.legalMovesFrom(it) }.orEmpty()
		val vKeep = inSquare != null && vMoves.isNotEmpty()
		mutableState.update { it.copy(selected = if (vKeep) inSquare else null, targets = if (vKeep) vMoves.map { vMove -> vMove.to }.toSet() else emptySet(), promotion = null) }
	}

	/**
	 * Joue un coup de variante, ou ouvre le choix de la pièce pour une promotion.
	 */
	private fun attemptMove(inFrom: Square, inTo: Square) {
		val vState = mutableState.value
		val vGame = vState.shownGame ?: return
		val vPosition = defaultChessRules().positionFromFen(fenAt(vGame, vState.selectedPly))
		val vPromotes = vPosition.legalMovesFrom(inFrom).any { it.to == inTo && it.promotion != null }
		if (vPromotes) {
			val vColor = vPosition.pieceAt(inFrom)?.color ?: return
			mutableState.update { it.copy(promotion = PendingPromotion(inFrom, inTo, vColor)) }
			return
		}
		play(Move(inFrom, inTo))
	}

	/**
	 * Joue un coup dans la position affichée : avance si c'est le coup suivant, sinon crée ou prolonge la
	 * variante, puis lance son analyse.
	 */
	private fun play(inMove: Move) {
		val vState = mutableState.value
		val vGame = vState.game ?: return
		val vStep = Variants.play(vGame, vState.analysis, vState.variant, vState.selectedPly, inMove.toUci())
		if (vStep.variant == null) variantJob?.cancel()
		mutableState.update { it.copy(variant = vStep.variant, selectedPly = vStep.ply, selected = null, targets = emptySet(), promotion = null, variantError = false) }
		if (vStep.variant != null && vStep.variant != vState.variant) analyzeVariant()
	}

	/**
	 * Analyse les positions de la variante qui ne le sont pas encore, une par une (vitesse des réglages),
	 * et met à jour son bilan après chacune ; arrêtée si la variante change.
	 */
	private fun analyzeVariant() {
		variantJob?.cancel()
		variantJob = viewModelScope.launch {
			val vSpeed = container.settingsStore.settings.value.analysisSpeed
			val vReviewer = GameReviewer(container.openingBook())
			while (true) {
				val vVariant = mutableState.value.variant ?: return@launch
				if (vVariant.complete) {
					if (vVariant.review == null) mutableState.update { it.copy(variant = vVariant.copy(review = withContext(Dispatchers.Default) { Variants.review(vVariant, vReviewer) })) }
					return@launch
				}
				val vPosition = try {
					val vEngine = variantEngine ?: container.startEngine().also { variantEngine = it }
					GameAnalyzer(vEngine).analyzePosition(vVariant.game, vVariant.analysis.size, vSpeed.depth, GameAnalyzer.kDefaultLineCount, vSpeed.maxTimeMs)
				} catch (_: EngineException) {
					variantEngine?.close()
					variantEngine = null
					mutableState.update { it.copy(variantError = true) }
					return@launch
				}
				val vNext = vVariant.copy(analysis = vVariant.analysis + vPosition)
				val vReviewed = vNext.copy(review = withContext(Dispatchers.Default) { Variants.review(vNext, vReviewer) })
				// Variante changée pendant l'analyse : résultat oublié (la nouvelle analyse a déjà été lancée).
				if (mutableState.value.variant?.game != vVariant.game) return@launch
				mutableState.update { it.copy(variant = vReviewed) }
			}
		}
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
	 * Écran définitivement quitté : l'analyse continue dans la file, en arrière-plan ; le moteur des
	 * variantes est arrêté.
	 */
	override fun onCleared() {
		queue.unfocus(gameId)
		variantJob?.cancel()
		variantEngine?.close()
		variantEngine = null
	}

	companion object {
		/** Intervalle entre deux coups de la suite jouée depuis le commentaire. */
		private const val kLineStepMs = 1_000L

		/**
		 * Retourne la fabrique du ViewModel.
		 */
		fun factory(inContainer: AppContainer, inGameId: Long, inKind: GameKind?): ViewModelProvider.Factory =
			viewModelFactory { initializer { AnalysisViewModel(inContainer, inGameId, inKind) } }
	}
}
