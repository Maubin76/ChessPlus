package com.chessplus.app.game

import com.chessplus.core.model.Move
import com.chessplus.core.model.Piece
import com.chessplus.core.model.PieceType
import com.chessplus.core.model.Square
import com.chessplus.core.puzzle.MoveVerdict
import com.chessplus.core.puzzle.Puzzle
import com.chessplus.core.puzzle.PuzzleResult
import com.chessplus.core.puzzle.PuzzleSession
import com.chessplus.core.puzzle.PuzzleStatus
import com.chessplus.core.rules.ChessRules
import com.chessplus.core.rules.GameStatus
import com.chessplus.core.rules.NumberedMove
import com.chessplus.core.rules.formatMoveNumber
import com.chessplus.core.rules.sanLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * Logique de l'écran de jeu, indépendante d'Android : enchaînement des problèmes, coups du
 * joueur et de l'adversaire, indice, enregistrement des résultats et sauvegarde pour la reprise.
 *
 * Toutes les méthodes publiques sont appelées depuis le fil principal.
 *
 * @property scope portée des tâches (celle du ViewModel).
 * @property mode mode de l'écran (continu, ciblé, rejeu).
 * @property rules règles des échecs.
 * @property puzzles source des problèmes.
 * @property progress enregistrement des résultats et cote.
 * @property sessions sauvegarde du problème en cours.
 * @property challenges enregistrement des parties de défi.
 * @property preferences réglages de jeu (confirmation, enchaînement, difficulté).
 * @property daily puzzles du jour et jours résolus.
 * @property clock horloge (millisecondes).
 * @property opponentDelayMs pause avant la réponse de l'adversaire.
 * @property startDelayMs pause avant le premier coup de l'adversaire.
 * @property wrongMoveDelayMs durée d'affichage d'un mauvais coup avant son annulation.
 * @property challengeNextDelayMs pause entre un problème de défi réussi et le suivant.
 * @property solutionDelayMs durée d'affichage du coup attendu après une erreur en Survie.
 * @property rushDurationMs durée d'une partie de Rush.
 */
class GameController(
	private val scope: CoroutineScope,
	private val mode: GameMode,
	private val rules: ChessRules,
	private val puzzles: PuzzleProvider,
	private val progress: ProgressStore,
	private val sessions: SessionStore,
	private val challenges: ChallengeStore,
	private val clock: () -> Long,
	private val preferences: GamePreferences = GamePreferences.kDefault,
	private val daily: DailyStore = DailyStore.kNone,
	private val mistakes: MistakeStore = MistakeStore.kNone,
	private val opponentDelayMs: Long = kOpponentDelayMs,
	private val startDelayMs: Long = kStartDelayMs,
	private val wrongMoveDelayMs: Long = kWrongMoveDelayMs,
	private val challengeNextDelayMs: Long = kChallengeNextDelayMs,
	private val solutionDelayMs: Long = kSolutionDelayMs,
	private val rushDurationMs: Long = ChallengeRun.kRushDurationMs,
	private val autoNextDelayMs: Long = kAutoNextDelayMs,
) {
	/** État publié. */
	private val mutableState = MutableStateFlow(GameUiState())

	/** État de l'écran, observé par l'interface. */
	val state: StateFlow<GameUiState> = mutableState.asStateFlow()

	/** Problème en cours. */
	private var session: PuzzleSession? = null

	/** Vrai si le problème en cours modifie la cote. */
	private var rated = false

	/** Vrai si le résultat du problème en cours est enregistré. */
	private var resultRecorded = false

	/** Résultat enregistré du problème en cours. */
	private var recorded: RecordedResult? = null

	/** Date de début du problème en cours. */
	private var startedAt = 0L

	/** Moment où le joueur a pu jouer pour la première fois (après le coup de l'adversaire), ou null si inconnu. */
	private var playerStartedAt: Long? = null

	/** Numéro du coup du joueur où le problème a échoué (première erreur ou premier indice), ou null. */
	private var failedAtMove: Int? = null

	/** Cote actuelle du joueur. */
	private var rating = 0.0

	/** Message courant. */
	private var header: GameHeader = GameHeader.Loading

	/** Case sélectionnée. */
	private var selected: Square? = null

	/** Pastille courante. */
	private var badge: Pair<Square, BadgeKind>? = null

	/** Promotion en attente. */
	private var promotion: PendingPromotion? = null

	/** Position affichée à la place de la vraie pendant qu'un mauvais coup est montré, ou null. */
	private var displayOverride: Map<Square, Piece>? = null

	/** Compteur des coups affichés (déclenche les animations). */
	private var moveId = 0

	/** Animation du dernier coup. */
	private var animate = false

	/** Dernier retour haptique. */
	private var haptic: HapticEvent? = null

	/** Dernier son demandé. */
	private var sound: SoundEvent? = null

	/** Coup de l'adversaire programmé, ou chargement en cours. */
	private var pending: Job? = null

	/** Vrai pendant un chargement ou en attendant le coup de l'adversaire : le joueur ne peut pas jouer. */
	private var busy = false

	/** Tâches d'enregistrement en cours. */
	private val persistJobs = mutableListOf<Job>()

	/** Sérialise les écritures (résultat puis sauvegarde). */
	private val persistMutex = Mutex()

	/** Défi joué, ou null hors défi. */
	private val challengeKind: ChallengeKind? = (mode as? GameMode.Challenge)?.kind

	/** Partie de défi en cours ou terminée. */
	private var run: ChallengeRun? = null

	/** Meilleur score du défi (parties terminées comprises), ou null. */
	private var challengeBest: Int? = null

	/** Bilan de la partie de défi terminée. */
	private var challengeResult: ChallengeResult? = null

	/** Fin du chronomètre du Rush, ou null s'il n'a pas démarré. */
	private var endsAt: Long? = null

	/** Fin programmée du Rush. */
	private var timerJob: Job? = null

	/** Vrai si l'échiquier est retourné par le joueur. */
	private var flipped = false

	/** Coup en attente de confirmation, ou null. */
	private var pendingMove: Move? = null

	/** Revue de la solution : nombre de coups affichés, ou null pour la position réelle. */
	private var reviewPly: Int? = null

	/** Puzzles réussis pendant la session (écran ouvert). */
	private var sessionSolved = 0

	/** Puzzles ratés pendant la session. */
	private var sessionFailed = 0

	/** Variation du classement pendant la session. */
	private var sessionDelta = 0.0

	/** Début de la session (ouverture de l'écran), ou null avant [start]. */
	private var sessionStartedAt: Long? = null

	/** Somme des durées connues des puzzles terminés pendant la session. */
	private var sessionTimedMs = 0L

	/** Nombre de puzzles terminés pendant la session dont la durée est connue. */
	private var sessionTimedCount = 0

	/** Début du chronomètre du puzzle en cours. */
	private var clockStart: Long? = null

	/** Fin du chronomètre du puzzle en cours (puzzle terminé), ou null. */
	private var clockEnd: Long? = null

	/** Jour du puzzle du jour affiché, ou null hors puzzle du jour. */
	private var dailyDay: String? = (mode as? GameMode.Daily)?.day

	/** Jours dont le puzzle du jour a été réussi. */
	private var dailySolved: Set<String> = emptySet()

	/** Erreur rejouée (mode « Mes erreurs »), ou null. */
	private var mistakeItem: MistakeItem? = null

	/** Erreurs déjà proposées pendant la session (mode « Mes erreurs ») : chacune revient une fois au plus. */
	private val servedMistakes = mutableSetOf<String>()

	/** Vrai si le mode garde le puzzle en cours pour la reprise (Arcade seulement). */
	private val keepsSession = mode == GameMode.Continuous

	/**
	 * Démarre l'écran : en entraînement continu, reprend le problème sauvegardé s'il existe ;
	 * sinon (ou dans les autres modes) charge un nouveau problème.
	 */
	fun start() {
		sessionStartedAt = clock()
		busy = true
		pending = scope.launch {
			rating = progress.currentRating().rating
			if (challengeKind != null) {
				challengeBest = challenges.best(challengeKind)
				startRun(challengeKind)
				return@launch
			}
			if (mode is GameMode.Daily) {
				dailySolved = daily.solvedDays()
			}
			val vRestored = mode == GameMode.Continuous && restore()
			if (!vRestored) {
				val vFirstId = when (mode) {
					is GameMode.Replay -> mode.puzzleId
					is GameMode.Daily -> mode.puzzleId
					else -> null
				}
				val vFirst = vFirstId?.let { puzzles.byId(it) }
				if (vFirst != null) {
					load(vFirst)
				} else {
					loadNext(null)
				}
			}
		}
	}

	/**
	 * Gère un appui sur une case : sélection d'une pièce du joueur, ou coup vers une case possible.
	 */
	fun onSquareTap(inSquare: Square) {
		val vSession = session ?: return
		if (!isInteractive()) {
			return
		}
		val vFrom = selected
		if (vFrom != null && inSquare in targetsOf(vFrom)) {
			attemptMove(vFrom, inSquare, inAnimate = true)
			return
		}
		val vPiece = vSession.board.pieceAt(inSquare)
		selected = if (vPiece != null && vPiece.color == vSession.puzzle.playerColor && inSquare != vFrom) inSquare else null
		if (badge?.second == BadgeKind.Error) {
			badge = null
		}
		publish()
	}

	/**
	 * Gère le début d'un glisser : sélectionne la pièce si elle appartient au joueur.
	 */
	fun onDragStart(inSquare: Square) {
		val vSession = session ?: return
		if (!isInteractive()) {
			return
		}
		val vPiece = vSession.board.pieceAt(inSquare)
		if (vPiece != null && vPiece.color == vSession.puzzle.playerColor) {
			selected = inSquare
			if (badge?.second == BadgeKind.Error) {
				badge = null
			}
			publish()
		}
	}

	/**
	 * Gère un glisser-déposer d'une case à une autre (sans animation : la pièce est déjà sous le doigt).
	 */
	fun onDrop(inFrom: Square, inTo: Square?) {
		if (!isInteractive() || inTo == null || inTo == inFrom) {
			return
		}
		if (inTo in targetsOf(inFrom)) {
			attemptMove(inFrom, inTo, inAnimate = false)
		} else {
			selected = null
			publish()
		}
	}

	/**
	 * Termine une promotion avec la pièce choisie.
	 */
	fun onPromotionChosen(inType: PieceType) {
		val vPromotion = promotion ?: return
		promotion = null
		submit(Move(vPromotion.from, vPromotion.to, inType), inAnimate = true)
	}

	/**
	 * Annule une promotion.
	 */
	fun onPromotionDismissed() {
		promotion = null
		selected = null
		publish()
	}

	/**
	 * Indice : met en surbrillance la pièce à jouer (le puzzle compte alors comme raté).
	 */
	fun onHint() {
		val vSession = session ?: return
		if (!isInteractive() || challengeKind != null || vSession.hintedSquare != null) {
			return
		}
		noteFailure(vSession)
		val vSquare = vSession.hintPiece()
		selected = null
		if (badge?.second == BadgeKind.Error) {
			badge = null
		}
		header = GameHeader.HintPiece(vSession.board.pieceAt(vSquare)?.type ?: PieceType.Pawn)
		publish()
		persist()
	}

	/**
	 * Solution : joue le coup attendu (le puzzle compte alors comme raté) ; l'adversaire répond.
	 */
	fun onSolution() {
		val vSession = session ?: return
		if (!isInteractive() || challengeKind != null) {
			return
		}
		noteFailure(vSession)
		val vRevealCapture = vSession.expectedMove()?.let { isCapture(vSession, it) } ?: false
		val vMove = vSession.revealNextMove()
		requestSound(if (vRevealCapture) SoundKind.Capture else SoundKind.Move)
		showMove(inAnimate = true)
		badge = null
		selected = null
		if (vSession.status == PuzzleStatus.Solved) {
			finish()
		} else {
			header = GameHeader.Hint(vMove, vSession.puzzle.opponentColor)
			publish()
			persist()
			scheduleOpponent(opponentDelayMs)
		}
	}

	/**
	 * Revue de la solution d'un puzzle terminé : avance ou recule de [inDelta] coups (bornés entre la
	 * position de départ et le dernier coup ; au dernier, retour à la position réelle).
	 */
	fun onSolutionStep(inDelta: Int) {
		val vSession = session ?: return
		if (!canReviewSolution()) {
			return
		}
		val vLength = vSession.puzzle.moves.size
		val vCurrent = reviewPly ?: vLength
		val vNext = (vCurrent + inDelta).coerceIn(0, vLength)
		if (vNext == vCurrent) {
			return
		}
		reviewPly = if (vNext == vLength) null else vNext
		showMove(inAnimate = true)
		publish()
	}

	/**
	 * Revue de la solution : va au début (position du puzzle avant le coup de l'adversaire) ou à la fin.
	 */
	fun onSolutionJump(inToEnd: Boolean) {
		val vLength = session?.puzzle?.moves?.size ?: return
		onSolutionStep(if (inToEnd) vLength else -vLength)
	}

	/**
	 * Indique si la solution peut être revue : puzzle terminé, hors défi, rien en cours.
	 */
	private fun canReviewSolution(): Boolean = session?.status == PuzzleStatus.Solved && run == null && !busy

	/**
	 * Retourne la position après les [inPly] premiers coups de la solution.
	 */
	private fun solutionPosition(inSession: PuzzleSession, inPly: Int): Map<Square, Piece> {
		val vPosition = rules.positionFromFen(inSession.puzzle.fen)
		inSession.puzzle.moves.take(inPly).forEach { vPosition.play(it) }
		return Square.kAll.mapNotNull { vSquare -> vPosition.pieceAt(vSquare)?.let { vSquare to it } }.toMap()
	}

	/**
	 * Retourne la notation de toute la solution, le coup [inPly] souligné et les suivants atténués.
	 */
	private fun solutionNotation(inSession: PuzzleSession, inPly: Int): List<NotationToken> {
		val vTokens = mutableListOf<NotationToken>()
		sanLine(rules, inSession.puzzle.fen, inSession.puzzle.moves).forEachIndexed { inIndex, inMove ->
			val vKind = when {
				inIndex + 1 == inPly -> NotationKind.Selected
				inIndex + 1 < inPly -> NotationKind.Current
				else -> NotationKind.Upcoming
			}
			if (inMove.color == com.chessplus.core.model.Color.White || inIndex == 0) {
				vTokens.add(NotationToken(formatMoveNumber(inMove), if (vKind == NotationKind.Selected) NotationKind.Current else vKind))
			}
			vTokens.add(NotationToken(inMove.san, vKind))
		}
		return vTokens
	}

	/**
	 * Retourne l'échiquier.
	 */
	fun onFlip() {
		flipped = !flipped
		publish()
	}

	/**
	 * Passer : puzzle suivant. Un puzzle non terminé compte comme raté ; en défi, comme une erreur.
	 */
	fun onSkip() {
		if (mode is GameMode.Daily) {
			return
		}
		val vSession = session
		if (challengeKind != null) {
			if (vSession != null && run?.end == null && isInteractive()) {
				busy = true
				publish()
				pending = scope.launch { onChallengeMiss(vSession) }
			}
			return
		}
		if (vSession == null || vSession.status == PuzzleStatus.Solved) {
			onNext()
			return
		}
		if (!isInteractive()) {
			return
		}
		pending?.cancel()
		busy = true
		publish()
		pending = scope.launch {
			persistMutex.withLock {
				if (!resultRecorded) {
					val vDuration = durationMs()
					val vRecorded = recordResult(vSession, PuzzleResult.Failure, vDuration, failedAtMove ?: (vSession.solutionPly / 2 + 1))
					resultRecorded = true
					countResult(vRecorded, vDuration)
				}
			}
			loadNext(vSession.puzzle.id)
		}
	}

	/**
	 * Puzzle du jour : charge le puzzle d'un autre jour choisi dans le calendrier.
	 */
	fun onDailyDay(inDay: String) {
		if (mode !is GameMode.Daily || header == GameHeader.Loading) {
			return
		}
		pending?.cancel()
		busy = true
		publish()
		pending = scope.launch {
			val vPuzzle = daily.puzzleFor(inDay)
			if (vPuzzle == null) {
				busy = false
				publish()
				return@launch
			}
			dailyDay = inDay
			load(vPuzzle)
		}
	}

	/**
	 * Confirme le coup en attente (réglage « Confirmer les coups »).
	 */
	fun onConfirmMove() {
		val vMove = pendingMove ?: return
		pendingMove = null
		displayOverride = null
		submit(vMove, inAnimate = false)
	}

	/**
	 * Annule le coup en attente de confirmation.
	 */
	fun onCancelMove() {
		if (pendingMove == null) {
			return
		}
		pendingMove = null
		displayOverride = null
		showMove(inAnimate = true)
		publish()
	}

	/**
	 * Recommence le problème depuis la position de départ (un échec reste un échec).
	 */
	fun onRestart() {
		val vSession = session ?: return
		if (header == GameHeader.Loading || challengeKind != null) {
			return
		}
		pending?.cancel()
		busy = false
		displayOverride = null
		vSession.restart()
		reviewPly = null
		clockStart = clock()
		clockEnd = null
		showMove(inAnimate = true)
		selected = null
		badge = null
		promotion = null
		header = GameHeader.ToMove(vSession.puzzle.playerColor, afterCorrect = false)
		publish()
		persist()
		scheduleOpponent(startDelayMs)
	}

	/**
	 * Passe au problème suivant (disponible quand le problème est terminé).
	 */
	fun onNext() {
		val vSession = session
		if (challengeKind != null || mode is GameMode.Daily || vSession == null && header != GameHeader.NoPuzzle) {
			return
		}
		if (vSession != null && vSession.status != PuzzleStatus.Solved) {
			return
		}
		pending?.cancel()
		busy = true
		displayOverride = null
		publish()
		pending = scope.launch { loadNext(vSession?.puzzle?.id) }
	}

	/**
	 * Défi : abandonne la partie en cours (son score est enregistré).
	 */
	fun onAbandon() {
		if (run?.end == null) {
			endRun(ChallengeEnd.Abandoned)
		}
	}

	/**
	 * Défi : appelé quand le joueur quitte l'écran ; une partie en cours compte comme abandonnée.
	 */
	fun onLeave() = onAbandon()

	/**
	 * Défi : recommence une partie une fois la précédente terminée.
	 */
	fun onPlayAgain() {
		val vKind = challengeKind ?: return
		if (run?.end == null) {
			return
		}
		pending?.cancel()
		busy = true
		publish()
		pending = scope.launch { startRun(vKind) }
	}

	/**
	 * Attend la fin des tâches en cours (coup de l'adversaire, enregistrements). Pour les tests.
	 */
	suspend fun awaitIdle() {
		while (true) {
			val vJobs = listOfNotNull(pending) + synchronized(persistJobs) { persistJobs.toList() }
			if (vJobs.all { it.isCompleted }) {
				return
			}
			vJobs.joinAll()
		}
	}

	/**
	 * Reprend le problème sauvegardé ; retourne faux s'il n'y en a pas ou s'il est inutilisable.
	 */
	private suspend fun restore(): Boolean {
		val vSaved = sessions.load() ?: return false
		val vPuzzle = puzzles.byId(vSaved.snapshot.puzzleId) ?: return false
		val vSession = runCatching { PuzzleSession.restore(vPuzzle, rules, vSaved.snapshot) }.getOrNull() ?: return false
		busy = false
		session = vSession
		playerStartedAt = null
		failedAtMove = null
		rated = vSaved.rated
		resultRecorded = vSaved.resultRecorded
		recorded = if (resultRecorded) progress.lastResult(vPuzzle.id) else null
		startedAt = vSaved.startedAt
		clockStart = clock()
		clockEnd = if (vSession.status == PuzzleStatus.Solved) clockStart else null
		pendingMove = null
		reviewPly = null
		showMove(inAnimate = false)
		when (vSession.status) {
			PuzzleStatus.Solved -> {
				header = finishedHeader(vSession)
				publish()
			}
			PuzzleStatus.PlayerToMove -> {
				header = GameHeader.ToMove(vPuzzle.playerColor, afterCorrect = vSession.solutionPly > 1)
				publish()
			}
			PuzzleStatus.OpponentToMove -> {
				header = GameHeader.ToMove(vPuzzle.playerColor, afterCorrect = false)
				publish()
				scheduleOpponent(startDelayMs)
			}
		}
		return true
	}

	/**
	 * Charge le prochain problème du mode et programme le premier coup de l'adversaire.
	 */
	private suspend fun loadNext(inExcludeId: String?) {
		if (keepsSession) {
			sessions.clear()
		}
		if (mode is GameMode.MyErrors) {
			val vItem = mistakes.next(servedMistakes)
			mistakeItem = vItem
			if (vItem == null) {
				busy = false
				session = null
				header = GameHeader.NoPuzzle
				publish()
				return
			}
			servedMistakes += vItem.puzzle.id
			load(vItem.puzzle)
			return
		}
		val vOffset = if (mode == GameMode.Continuous || mode is GameMode.Daily) preferences.difficultyOffset else 0
		val vPuzzle: Puzzle? = puzzles.next(rating + vOffset, inExcludeId, mode)
		if (vPuzzle == null) {
			busy = false
			session = null
			header = GameHeader.NoPuzzle
			publish()
			return
		}
		load(vPuzzle)
	}

	/**
	 * Démarre un problème donné et programme le premier coup de l'adversaire.
	 */
	private suspend fun load(inPuzzle: Puzzle) {
		if (keepsSession) {
			sessions.clear()
		}
		val vPuzzle = inPuzzle
		busy = false
		session = PuzzleSession.start(vPuzzle, rules)
		playerStartedAt = null
		failedAtMove = null
		rated = mode !is GameMode.Replay && mode !is GameMode.MyErrors && challengeKind == null && puzzles.isNew(vPuzzle.id)
		resultRecorded = false
		recorded = null
		startedAt = clock()
		clockStart = startedAt
		clockEnd = null
		pendingMove = null
		reviewPly = null
		selected = null
		badge = null
		promotion = null
		displayOverride = null
		showMove(inAnimate = false)
		header = GameHeader.ToMove(vPuzzle.playerColor, afterCorrect = false)
		publish()
		persist()
		scheduleOpponent(startDelayMs)
	}

	/**
	 * Programme le coup de l'adversaire après une pause, pour laisser le temps de voir la position.
	 */
	private fun scheduleOpponent(inDelayMs: Long) {
		busy = true
		publish()
		pending = scope.launch {
			delay(inDelayMs)
			busy = false
			val vSession = session ?: return@launch
			if (vSession.status != PuzzleStatus.OpponentToMove) {
				publish()
				return@launch
			}
			val vOpponentCapture = isCapture(vSession, vSession.puzzle.moves[vSession.solutionPly])
			vSession.playOpponentMove()
			requestSound(if (vOpponentCapture) SoundKind.Capture else SoundKind.Move)
			if (vSession.solutionPly == 1 && playerStartedAt == null && !resultRecorded) {
				playerStartedAt = clock()
			}
			showMove(inAnimate = true)
			if (header !is GameHeader.Wrong) {
				badge = null
			}
			header = GameHeader.ToMove(vSession.puzzle.playerColor, afterCorrect = vSession.solutionPly > 1)
			publish()
			persist()
		}
	}

	/**
	 * Joue un coup du joueur, ou ouvre le choix de la pièce pour une promotion.
	 */
	private fun attemptMove(inFrom: Square, inTo: Square, inAnimate: Boolean) {
		val vSession = session ?: return
		if (vSession.isPromotion(inFrom, inTo)) {
			promotion = PendingPromotion(inFrom, inTo, vSession.puzzle.playerColor)
			selected = inFrom
			publish()
			return
		}
		val vMove = Move(inFrom, inTo)
		if (preferences.confirmMoves) {
			val vShown = boardPieces(vSession).toMutableMap()
			vShown.remove(inFrom)?.let { vShown[inTo] = it }
			displayOverride = vShown
			pendingMove = vMove
			selected = null
			showMove(inAnimate)
			publish()
			return
		}
		submit(vMove, inAnimate)
	}

	/**
	 * Soumet un coup à la session et met à jour l'affichage selon le verdict.
	 */
	private fun submit(inMove: Move, inAnimate: Boolean) {
		val vSession = session ?: return
		selected = null
		if (mode is GameMode.MyErrors && vSession.status == PuzzleStatus.PlayerToMove && vSession.board.legalMovesFrom(inMove.from).contains(inMove) && !vSession.isAccepted(inMove)) {
			judge(inMove, inAnimate)
			return
		}
		val vCapture = isCapture(vSession, inMove)
		when (val vVerdict = vSession.submitMove(inMove)) {
			MoveVerdict.Illegal -> publish()
			MoveVerdict.Correct -> {
				requestSound(if (vCapture) SoundKind.Capture else SoundKind.Move)
				showMove(inAnimate)
				badge = null
				header = GameHeader.Correct(vSession.puzzle.opponentColor)
				publish()
				persist()
				scheduleOpponent(opponentDelayMs)
			}
			is MoveVerdict.Solved -> onSolved(vSession, inMove, inAnimate)
			MoveVerdict.Wrong -> showWrongMove(inMove, inAnimate)
		}
	}

	/**
	 * Dernier coup trouvé : son, retour haptique et visuel de réussite (même après une erreur), puis
	 * fin du puzzle ou puzzle de défi suivant.
	 */
	private fun onSolved(inSession: PuzzleSession, inMove: Move, inAnimate: Boolean) {
		requestSound(SoundKind.Success)
		showMove(inAnimate)
		badge = inMove.to to BadgeKind.Success
		requestHaptic(true)
		val vRun = run
		if (vRun != null) {
			vRun.onSolved(inSession.puzzle.rating)
			recordChallengeResult(inSession, PuzzleResult.Success)
			header = GameHeader.Solved
			scheduleNextChallenge(challengeNextDelayMs)
		} else {
			finish()
		}
	}

	/**
	 * Mes erreurs : un coup qui n'est ni le meilleur ni un coup accepté est montré, puis jugé par le
	 * moteur ; presque aussi bon que le meilleur, il termine le puzzle, sinon c'est une erreur.
	 */
	private fun judge(inMove: Move, inAnimate: Boolean) {
		val vSession = session ?: return
		val vShown = boardPieces(vSession).toMutableMap()
		vShown.remove(inMove.from)?.let { inPiece -> vShown[inMove.to] = inMove.promotion?.let { Piece(inPiece.color, it) } ?: inPiece }
		displayOverride = vShown
		showMove(inAnimate)
		badge = null
		header = GameHeader.Checking
		busy = true
		publish()
		pending = scope.launch {
			val vGood = mistakes.judge(vSession.puzzle.id, inMove)
			displayOverride = null
			busy = false
			if (vGood) {
				vSession.acceptJudgedMove(inMove)
				onSolved(vSession, inMove, inAnimate = false)
			} else {
				vSession.submitMove(inMove)
				showWrongMove(inMove, inAnimate = false)
			}
		}
	}

	/**
	 * Montre un mauvais coup : la pièce va sur la case visée avec une pastille d'erreur, puis
	 * revient à sa place. Le joueur ne peut pas jouer pendant ce temps.
	 */
	private fun showWrongMove(inMove: Move, inAnimate: Boolean) {
		val vSession = session ?: return
		noteFailure(vSession)
		val vShown = boardPieces(vSession).toMutableMap()
		vShown.remove(inMove.from)?.let { inPiece -> vShown[inMove.to] = inMove.promotion?.let { Piece(inPiece.color, it) } ?: inPiece }
		displayOverride = vShown
		showMove(inAnimate)
		requestSound(SoundKind.Error)
		badge = inMove.to to BadgeKind.Error
		header = GameHeader.Wrong
		requestHaptic(false)
		busy = true
		publish()
		persist()
		pending = scope.launch {
			delay(wrongMoveDelayMs)
			displayOverride = null
			badge = null
			showMove(inAnimate = true)
			if (run != null) {
				onChallengeMiss(vSession)
				return@launch
			}
			busy = false
			publish()
		}
	}

	/**
	 * Démarre une partie de défi et charge son premier problème.
	 */
	private suspend fun startRun(inKind: ChallengeKind) {
		timerJob?.cancel()
		run = ChallengeRun(inKind, rating.roundToInt(), clock())
		challengeResult = null
		endsAt = null
		nextChallengePuzzle()
	}

	/**
	 * Charge le prochain problème de la partie de défi ; démarre le chronomètre du Rush au premier.
	 */
	private suspend fun nextChallengePuzzle() {
		val vRun = run ?: return
		val vPuzzle = puzzles.challengeNext(vRun.targetRating(), vRun.searchHalfWidth(), vRun.includesSeen(), vRun.playedIds)
		if (vPuzzle == null) {
			endRun(ChallengeEnd.NoPuzzle)
			return
		}
		vRun.onServed(vPuzzle.id)
		if (vRun.kind == ChallengeKind.Rush && endsAt == null) {
			endsAt = clock() + rushDurationMs
			timerJob = scope.launch {
				delay(rushDurationMs)
				endRun(ChallengeEnd.TimeUp)
			}
		}
		load(vPuzzle)
	}

	/**
	 * Programme le problème de défi suivant après une pause.
	 */
	private fun scheduleNextChallenge(inDelayMs: Long) {
		busy = true
		publish()
		pending = scope.launch {
			delay(inDelayMs)
			nextChallengePuzzle()
		}
	}

	/**
	 * Défi : après un mauvais coup, Survie retire une vie et montre le coup attendu ; Rush passe
	 * directement au problème suivant.
	 */
	private suspend fun onChallengeMiss(inSession: PuzzleSession) {
		val vRun = run ?: return
		recordChallengeResult(inSession, PuzzleResult.Failure)
		val vLost = vRun.onMissed()
		if (vRun.kind == ChallengeKind.Survival) {
			val vMove = inSession.revealNextMove()
			showMove(inAnimate = true)
			header = GameHeader.Missed(vMove)
			publish()
			delay(solutionDelayMs)
			if (vLost) {
				endRun(ChallengeEnd.NoLives)
				return
			}
		}
		nextChallengePuzzle()
	}

	/**
	 * Défi : enregistre le puzzle comme une tentative non notée (statistiques, historique, objectif,
	 * sans effet sur le classement). L'enregistrement survit à la fin de la partie et à la fermeture de l'écran.
	 */
	private fun recordChallengeResult(inSession: PuzzleSession, inResult: PuzzleResult) {
		val vDuration = durationMs()
		run?.addDuration(vDuration)
		val vFailedAt = if (inResult == PuzzleResult.Failure) failedAtMove ?: (inSession.solutionPly / 2 + 1) else null
		val vMistakes = inSession.mistakeCount
		val vRevealed = inSession.revealedCount
		val vJob = scope.launch(NonCancellable) {
			persistMutex.withLock { progress.record(inSession.puzzle, inResult, vMistakes, vRevealed, false, vDuration, vFailedAt, inReviewable = false) }
		}
		synchronized(persistJobs) {
			persistJobs.removeAll { it.isCompleted }
			persistJobs.add(vJob)
		}
	}

	/**
	 * Termine la partie de défi : bilan, record, enregistrement (qui survit à la fermeture de l'écran).
	 */
	private fun endRun(inEnd: ChallengeEnd) {
		val vRun = run ?: return
		if (vRun.end != null) {
			return
		}
		vRun.end = inEnd
		timerJob?.cancel()
		pending?.cancel()
		busy = false
		selected = null
		promotion = null
		displayOverride = null
		val vPrevious = challengeBest ?: 0
		val vBest = maxOf(vPrevious, vRun.score)
		challengeBest = vBest
		challengeResult = ChallengeResult(inEnd, vRun.score, vBest, vRun.score > vPrevious, vRun.bestPuzzleRating, vRun.misses, vRun.averageDurationMs)
		header = GameHeader.ChallengeOver(inEnd)
		publish()
		if (inEnd != ChallengeEnd.Abandoned || vRun.score > 0) {
			val vDuration = clock() - vRun.startedAt
			val vJob = scope.launch(NonCancellable) { challenges.save(vRun.kind, vRun.score, vRun.bestPuzzleRating, vDuration) }
			synchronized(persistJobs) {
				persistJobs.removeAll { it.isCompleted }
				persistJobs.add(vJob)
			}
		}
	}

	/**
	 * Mémorise le coup du joueur où le problème échoue, à la première erreur ou au premier indice.
	 */
	private fun noteFailure(inSession: PuzzleSession) {
		if (failedAtMove == null && !resultRecorded) {
			failedAtMove = inSession.solutionPly / 2 + 1
		}
	}

	/**
	 * Retourne la durée de résolution, ou null si elle est inconnue ou anormalement longue
	 * (problème laissé de côté).
	 */
	private fun durationMs(): Long? {
		val vStart = playerStartedAt ?: return null
		val vDuration = clock() - vStart
		return vDuration.takeIf { it in 0..kMaxDurationMs }
	}

	/**
	 * Retourne les pièces de la position réelle de la session.
	 */
	private fun boardPieces(inSession: PuzzleSession): Map<Square, Piece> =
		Square.kAll.mapNotNull { vSquare -> inSession.board.pieceAt(vSquare)?.let { vSquare to it } }.toMap()

	/**
	 * Termine le problème : message final, bilan, enregistrement.
	 */
	private fun finish() {
		val vSession = session ?: return
		clockEnd = clock()
		header = finishedHeader(vSession)
		publish()
		persist()
		if (preferences.autoNext && vSession.result == PuzzleResult.Success && mode !is GameMode.Daily) {
			pending = scope.launch {
				delay(autoNextDelayMs)
				onNext()
			}
		}
	}

	/**
	 * Compte un résultat enregistré, et sa durée si elle est connue, dans le bilan de la session.
	 */
	private fun countResult(inRecorded: RecordedResult, inDurationMs: Long?) {
		if (inRecorded.result == PuzzleResult.Success) sessionSolved++ else sessionFailed++
		if (inDurationMs != null) {
			sessionTimedMs += inDurationMs
			sessionTimedCount++
		}
		sessionDelta += inRecorded.ratingAfter - inRecorded.ratingBefore
		rating = inRecorded.ratingAfter
	}

	/**
	 * Retourne le message final d'un problème terminé.
	 */
	private fun finishedHeader(inSession: PuzzleSession): GameHeader = GameHeader.Finished(
		success = inSession.result == PuzzleResult.Success,
		mate = inSession.board.status() == GameStatus.Checkmate,
		hintsUsed = inSession.revealedCount > 0,
	)

	/**
	 * Enregistre le résultat dès qu'il est connu (une seule fois), puis sauvegarde le problème.
	 */
	private fun persist() {
		if (challengeKind != null) {
			return
		}
		val vSession = session ?: return
		val vJob = scope.launch {
			persistMutex.withLock {
				val vResult = vSession.result
				if (!resultRecorded && vResult != null) {
					val vDuration = durationMs()
					val vRecorded = recordResult(vSession, vResult, vDuration, if (vResult == PuzzleResult.Failure) failedAtMove else null)
					recorded = vRecorded
					resultRecorded = true
					countResult(vRecorded, vDuration)
					if (mode is GameMode.Daily) {
						dailySolved = daily.solvedDays()
					}
					publish()
				}
				if (keepsSession) {
					sessions.save(SavedSession(vSession.snapshot(), rated, resultRecorded, startedAt))
				}
			}
		}
		synchronized(persistJobs) {
			persistJobs.removeAll { it.isCompleted }
			persistJobs.add(vJob)
		}
	}

	/**
	 * Enregistre le résultat d'un puzzle dans la progression. Dans le mode « Mes erreurs », rien n'est
	 * enregistré (ce ne sont pas des puzzles de la base, ni notés) : une erreur retrouvée sort de la liste.
	 */
	private suspend fun recordResult(inSession: PuzzleSession, inResult: PuzzleResult, inDurationMs: Long?, inFailedAtMove: Int?): RecordedResult {
		if (mode is GameMode.MyErrors) {
			if (inResult == PuzzleResult.Success) {
				mistakes.markSolved(inSession.puzzle.id)
			}
			return RecordedResult(inResult, rating, rating)
		}
		return progress.record(inSession.puzzle, inResult, inSession.mistakeCount, inSession.revealedCount, rated, inDurationMs, inFailedAtMove)
	}

	/**
	 * Signale qu'un nouveau coup est affiché.
	 */
	private fun showMove(inAnimate: Boolean) {
		moveId++
		animate = inAnimate
	}

	/**
	 * Demande un son.
	 */
	private fun requestSound(inKind: SoundKind) {
		sound = SoundEvent((sound?.id ?: 0) + 1, inKind)
	}

	/**
	 * Indique si un coup prend une pièce (prise en passant comprise), avant qu'il soit joué.
	 */
	private fun isCapture(inSession: PuzzleSession, inMove: Move): Boolean {
		if (inSession.board.pieceAt(inMove.to) != null) {
			return true
		}
		val vPiece = inSession.board.pieceAt(inMove.from) ?: return false
		return vPiece.type == PieceType.Pawn && inMove.from.file != inMove.to.file
	}

	/**
	 * Demande un retour haptique.
	 */
	private fun requestHaptic(inSuccess: Boolean) {
		haptic = HapticEvent((haptic?.id ?: 0) + 1, inSuccess)
	}

	/**
	 * Indique si le joueur peut jouer maintenant.
	 */
	private fun isInteractive(): Boolean {
		val vSession = session ?: return false
		return vSession.status == PuzzleStatus.PlayerToMove && promotion == null && !busy && run?.end == null && pendingMove == null
	}

	/**
	 * Retourne les cases d'arrivée possibles d'une pièce.
	 */
	private fun targetsOf(inFrom: Square): Set<Square> = session?.board?.legalMovesFrom(inFrom)?.map { it.to }?.toSet() ?: emptySet()

	/**
	 * Retourne la notation des coups joués depuis la FEN, puis le numéro du coup à trouver et « ? ».
	 */
	private fun notationOf(inSession: PuzzleSession): List<NotationToken> {
		val vLine = sanLine(rules, inSession.puzzle.fen, inSession.playedMoves)
		val vTokens = mutableListOf<NotationToken>()
		vLine.forEachIndexed { inIndex, inMove ->
			if (inMove.color == com.chessplus.core.model.Color.White || inIndex == 0) {
				vTokens.add(NotationToken(formatMoveNumber(inMove), NotationKind.Past))
			}
			vTokens.add(NotationToken(inMove.san, NotationKind.Past))
		}
		if (inSession.status == PuzzleStatus.PlayerToMove) {
			val vLast = vLine.lastOrNull()
			val vColor = inSession.puzzle.playerColor
			val vNumber = when {
				vLast == null -> 1
				vLast.color == com.chessplus.core.model.Color.Black -> vLast.number + 1
				else -> vLast.number
			}
			vTokens.add(NotationToken(formatMoveNumber(NumberedMove(vNumber, vColor, "")), NotationKind.Current))
			vTokens.add(NotationToken("?", NotationKind.Pending))
		}
		return vTokens
	}

	/**
	 * Publie l'état courant.
	 */
	private fun publish() {
		val vSession = session
		val vRecorded = recorded
		val vSummary = if (vSession != null && vSession.status == PuzzleStatus.Solved && vRecorded != null) {
			GameSummary(
				result = vRecorded.result,
				mistakes = vSession.mistakeCount,
				revealed = vSession.revealedCount,
				ratingBefore = vRecorded.ratingBefore,
				ratingAfter = vRecorded.ratingAfter,
				rated = rated,
				puzzleRating = vSession.puzzle.rating,
				themes = vSession.puzzle.themes,
			)
		} else {
			null
		}
		mutableState.value = GameUiState(
			header = header,
			pieces = displayOverride ?: vSession?.let { vReviewed -> reviewPly?.let { solutionPosition(vReviewed, it) } ?: boardPieces(vReviewed) } ?: emptyMap(),
			orientation = (vSession?.puzzle?.playerColor ?: com.chessplus.core.model.Color.White).let { if (flipped) it.opposite() else it },
			sideToMove = vSession?.puzzle?.playerColor ?: com.chessplus.core.model.Color.White,
			puzzleId = vSession?.puzzle?.id,
			puzzleRating = vSession?.puzzle?.rating?.takeIf { mode !is GameMode.MyErrors },
			puzzleThemes = vSession?.puzzle?.themes ?: com.chessplus.core.model.ThemeSet.kEmpty,
			showThemeTag = mode is GameMode.Targeted,
			notation = vSession?.let { vNoted -> reviewPly?.let { solutionNotation(vNoted, it) } ?: notationOf(vNoted) } ?: emptyList(),
			solutionPly = reviewPly,
			solutionLength = if (canReviewSolution()) vSession?.puzzle?.moves?.size ?: 0 else 0,
			remainingMoves = vSession?.let { it.puzzle.playerMoveCount - it.solutionPly / 2 } ?: 0,
			clockStart = clockStart,
			clockEnd = clockEnd,
			tally = run?.let { SessionTally(it.score, it.misses, null, it.averageDurationMs) }
				?: SessionTally(sessionSolved, sessionFailed, sessionDelta.roundToInt(), if (sessionTimedCount == 0) null else sessionTimedMs / sessionTimedCount),
			sessionRecap = mode == GameMode.Continuous || mode is GameMode.Targeted || mode == GameMode.Review || mode is GameMode.MyErrors,
			isReview = mode == GameMode.Review,
			isMistakes = mode is GameMode.MyErrors,
			mistake = mistakeItem?.takeIf { vSession != null }?.let { MistakeUi(it.moveNumber, it.playedSan, it.playedClass) },
			keepsPuzzle = keepsSession,
			sessionStartedAt = sessionStartedAt,
			pendingConfirm = pendingMove != null,
			solutionEnabled = isInteractive() && challengeKind == null,
			skipEnabled = mode !is GameMode.Daily && (vSession != null && (vSession.status == PuzzleStatus.Solved || isInteractive()) && run?.end == null) || header == GameHeader.NoPuzzle,
			challengeBest = challengeBest,
			daily = dailyDay?.let { DailyUi(it, DailyDays.keyOf(clock()), dailySolved) },
			lastMove = if (vSession != null && reviewPly != null) vSession.puzzle.moves.getOrNull(reviewPly!! - 1) else vSession?.lastMove,
			moveId = moveId,
			animateMove = animate,
			selected = selected,
			hint = vSession?.hintedSquare,
			targets = selected?.let { targetsOf(it) } ?: emptySet(),
			badge = badge,
			interactive = isInteractive(),
			rating = kotlin.math.round(rating).toInt(),
			hintEnabled = isInteractive() && challengeKind == null && vSession?.hintedSquare == null,
			nextEnabled = vSession?.status == PuzzleStatus.Solved || header == GameHeader.NoPuzzle,
			promotion = promotion,
			summary = vSummary,
			haptic = haptic,
			sound = sound,
			challenge = run?.let { ChallengeUi(it.kind, it.score, it.lives, endsAt, challengeResult) },
		)
	}

	companion object {
		/** Pause avant la réponse de l'adversaire. */
		const val kOpponentDelayMs = 600L

		/** Pause avant le premier coup de l'adversaire. */
		const val kStartDelayMs = 700L

		/** Durée d'affichage d'un mauvais coup avant qu'il soit annulé. */
		const val kWrongMoveDelayMs = 900L

		/** Durée de résolution au-delà de laquelle elle n'est pas enregistrée (problème laissé de côté). */
		const val kMaxDurationMs = 15L * 60 * 1000

		/** Pause entre un problème de défi réussi et le suivant. */
		const val kChallengeNextDelayMs = 500L

		/** Durée d'affichage du coup attendu après une erreur en Survie. */
		const val kSolutionDelayMs = 1200L

		/** Pause avant le puzzle suivant quand l'enchaînement automatique est activé. */
		const val kAutoNextDelayMs = 1200L
	}
}
