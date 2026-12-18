package com.chessplus.app.analysis

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameMove
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.retry.Retry
import com.chessplus.analysis.review.AnalysisPass
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.MoveComments
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.analysis.review.WinChances
import com.chessplus.app.R
import com.chessplus.app.game.PromotionDialog
import com.chessplus.app.ui.board.ChessBoard
import com.chessplus.app.ui.board.EvalBar
import com.chessplus.app.ui.components.Chip
import com.chessplus.app.ui.components.IconButtonOutlined
import com.chessplus.app.ui.components.ListGroup
import com.chessplus.app.ui.components.ListRow
import com.chessplus.app.ui.components.PlainIconButton
import com.chessplus.app.ui.components.PrimaryButton
import com.chessplus.app.ui.components.ProgressBar
import com.chessplus.app.ui.components.SecondaryButton
import com.chessplus.app.ui.components.SurfaceCard
import com.chessplus.app.ui.components.Tag
import com.chessplus.app.ui.components.TopBar
import com.chessplus.app.ui.theme.ChessPlusTheme
import com.chessplus.core.model.Color
import com.chessplus.core.model.Move
import com.chessplus.core.model.Piece
import com.chessplus.core.model.PieceType
import com.chessplus.core.model.Square
import com.chessplus.core.rules.defaultChessRules

/** Largeur de la barre d'évaluation. */
private val kEvalBarWidth = 16.dp

/** Écart entre la barre d'évaluation et l'échiquier, et marge extérieure de chaque côté. */
private val kBoardGap = 4.dp

/** Hauteur du bandeau d'un joueur. */
private val kPlayerBarHeight = 40.dp

/** Classifications qui montrent en bleu la meilleure réponse de l'adversaire, ce qui explique la faute. */
private val kRefutedClasses = setOf(MoveClass.Inaccuracy, MoveClass.Mistake, MoveClass.Miss, MoveClass.Blunder)

/**
 * Actions de l'écran d'analyse.
 *
 * @property onBack retour à l'onglet Analyse.
 * @property onFlip retournement de l'échiquier.
 * @property onSelectPly affichage d'une position (nombre de demi-coups joués).
 * @property onAnalyze analyse (ou nouvelle analyse) de la partie.
 * @property onReload nouveau téléchargement de la partie.
 * @property onRetry lancement du mode « Mes erreurs » sur les erreurs de la partie, avec le camp du joueur.
 * @property onSelectGamePly affichage d'une position de la partie elle-même (liste des coups, graphique), en quittant la variante.
 * @property onExitVariant retour de la variante à la partie.
 * @property onTap case touchée sur l'échiquier (coup de variante).
 * @property onDragStart début du glissement d'une pièce.
 * @property onDrop fin du glissement (case d'arrivée, ou null hors de l'échiquier).
 * @property onPromotion pièce choisie pour une promotion.
 * @property onPromotionDismiss promotion annulée.
 * @property onPlayLine commentaire touché : joue la suite du moteur en variante (ou l'arrête).
 */
data class AnalysisActions(
	val onBack: () -> Unit,
	val onFlip: () -> Unit,
	val onSelectPly: (Int) -> Unit,
	val onAnalyze: () -> Unit,
	val onReload: () -> Unit,
	val onRetry: (Boolean) -> Unit = {},
	val onSelectGamePly: (Int) -> Unit = onSelectPly,
	val onExitVariant: () -> Unit = {},
	val onTap: (Square) -> Unit = {},
	val onDragStart: (Square) -> Unit = {},
	val onDrop: (Square, Square?) -> Unit = { _, _ -> },
	val onPromotion: (PieceType) -> Unit = {},
	val onPromotionDismiss: () -> Unit = {},
	val onPlayLine: () -> Unit = {},
)

/**
 * Écran d'analyse : branche le ViewModel sur le contenu.
 */
@Composable
fun AnalysisScreen(inViewModel: AnalysisViewModel, inCoordinates: Boolean, inOnBack: () -> Unit, inOnRetry: (Boolean) -> Unit = {}) {
	val vState by inViewModel.state.collectAsStateWithLifecycle()
	// Partie affichée : en tête de file et à pleine puissance ; quittée, elle continue en arrière-plan.
	DisposableEffect(inViewModel) {
		inViewModel.onShown()
		onDispose { inViewModel.onHidden() }
	}
	AnalysisContent(
		vState,
		inCoordinates,
		AnalysisActions(
			inOnBack, inViewModel::flip, inViewModel::selectPly, inViewModel::analyze, inViewModel::load, inOnRetry,
			onSelectGamePly = inViewModel::selectGamePly,
			onExitVariant = inViewModel::exitVariant,
			onTap = inViewModel::onSquareTap,
			onDragStart = inViewModel::onDragStart,
			onDrop = inViewModel::onDrop,
			onPromotion = inViewModel::onPromotionChosen,
			onPromotionDismiss = inViewModel::onPromotionDismissed,
			onPlayLine = inViewModel::playBestLine,
		),
	)
}

/**
 * Pièces d'une position donnée en FEN.
 */
fun piecesOfFen(inFen: String): Map<Square, Piece> = defaultChessRules().positionFromFen(inFen).let { vPosition ->
	Square.kAll.mapNotNull { vSquare -> vPosition.pieceAt(vSquare)?.let { vSquare to it } }.toMap()
}

/**
 * Contenu de l'écran d'analyse, sans état métier (prévisualisable), sur le modèle de l'écran de jeu :
 * barre du haut, bandeaux des joueurs, échiquier presque bord à bord avec la barre d'évaluation à sa
 * gauche, puis le commentaire, le bilan et les coups qui défilent ; navigation en bas, à portée de pouce.
 * Une fois la partie analysée, un coup joué sur l'échiquier ouvre une variante, affichée comme la partie
 * (évaluation, classifications, flèches, commentaire) avec sa carte « Variante ». Sous l'échiquier, un
 * balayage vers la droite ouvre le volet Bilan, vers la gauche le volet Coups ([SidePanels]).
 *
 * @param inState état de l'écran.
 * @param inCoordinates vrai pour afficher les coordonnées.
 * @param inActions actions.
 * @param inInitialPanel volet ouvert au départ (captures d'écran), ou null.
 */
@Composable
fun AnalysisContent(inState: AnalysisUiState, inCoordinates: Boolean, inActions: AnalysisActions, inInitialPanel: AnalysisPanel? = null) {
	val vColors = ChessPlusTheme.colors
	val vGame = inState.game
	val vPanels = remember { SidePanelsState(inInitialPanel) }
	val vScope = rememberCoroutineScope()
	BoxWithConstraints(Modifier.fillMaxSize()) {
		val vPanelWidth = maxWidth * kPanelRatio
		val vPanelPx = with(LocalDensity.current) { vPanelWidth.toPx() }
		Column(Modifier.fillMaxSize().background(vColors.surface).statusBarsPadding()) {
			TopBar(vGame?.eco?.let { stringResource(R.string.analysis_title_eco, it) } ?: stringResource(R.string.analysis_title), inActions.onBack) {
				if (vGame != null) {
					PlainIconButton(R.drawable.ic_ln_flip, stringResource(R.string.analysis_flip), inActions.onFlip)
				}
			}
			if (vGame == null) {
				LoadingOrError(inState, inActions)
				return@Column
			}
			// Partie affichée : la variante explorée, sinon la partie.
			val vShown = inState.shownGame ?: vGame
			val vAnalysis = inState.shownAnalysis
			val vPly = inState.selectedPly
			val vFen = fenAt(vShown, vPly)
			val vPieces = remember(vFen) { piecesOfFen(vFen) }
			val vLastMove = if (vPly == 0) null else Move.fromUci(vShown.moves[vPly - 1].uci)
			val vMoveClass = inState.shownReview?.moves?.getOrNull(vPly - 1)?.moveClass
			val vPosition = vAnalysis.getOrNull(vPly)
			// Pendules figées à l'embranchement dans une variante (ses coups n'en ont pas).
			val vClockPly = inState.variant?.let { minOf(vPly, it.branchPly) } ?: vPly
			// Flèche du meilleur coup quand le coup joué ne l'était pas.
			val vBestBefore = vAnalysis.getOrNull(vPly - 1)?.bestMove
			val vArrows = if (vMoveClass != null && vMoveClass !in kTopClasses && vBestBefore != null) listOf(Move.fromUci(vBestBefore)) else emptyList()
			// Flèche bleue de la meilleure réponse de l'adversaire après une faute (ce que le coup joué permet).
			val vReplyAfter = vPosition?.bestMove
			val vReplyArrows = if (vMoveClass in kRefutedClasses && vReplyAfter != null) listOf(Move.fromUci(vReplyAfter)) else emptyList()
			val vWhiteToMove = vFen.split(' ').getOrNull(1) != "b"
			val vTopIsWhite = inState.flipped
			PlayerBar(if (vTopIsWhite) vGame.white else vGame.black, vTopIsWhite, clockAt(vGame, vClockPly, vTopIsWhite), vWhiteToMove == vTopIsWhite)
			// Barre d'évaluation à gauche, de la hauteur exacte de l'échiquier, qui prend le reste de la largeur.
			BoardWithEvalBar(
				inEvalBar = {
					// Position de variante pas encore analysée : dernière évaluation connue.
					val vBar = vPosition ?: vAnalysis.lastOrNull()
					EvalBar(vBar?.let { WinChances.winPercent(it.score) } ?: 50.0, vBar?.let { formatBarScore(it.score) }.orEmpty(), inState.flipped, Modifier.fillMaxSize())
				},
				inBoard = {
					ChessBoard(
						inPieces = vPieces,
						inOrientation = if (inState.flipped) Color.Black else Color.White,
						inLastMove = vLastMove,
						inMoveId = vPly,
						inAnimateMove = true,
						inSelected = inState.selected,
						inTargets = inState.targets,
						inBadge = null,
						inCoordinates = inCoordinates,
						inInteractive = inState.canExplore,
						inOnTap = inActions.onTap,
						inOnDragStart = inActions.onDragStart,
						inOnDrop = inActions.onDrop,
						inModifier = Modifier.fillMaxSize(),
						inArrows = vArrows,
						inReplyArrows = vReplyArrows,
						inCornerBadge = if (vLastMove != null && vMoveClass != null) vLastMove.to to { inSize -> MoveClassBadge(vMoveClass, inSize) } else null,
					)
				},
			)
			PlayerBar(if (vTopIsWhite) vGame.black else vGame.white, !vTopIsWhite, clockAt(vGame, vClockPly, !vTopIsWhite), vWhiteToMove != vTopIsWhite)
			// Sous l'échiquier : le balayage horizontal ouvre les volets (sur l'échiquier, il déplace les pièces).
			Column(Modifier.weight(1f).panelSwipe(vPanels, vScope, vPanelPx)) {
				MainList(vGame, inState, inActions, Modifier.weight(1f))
				BottomBar(vShown, inState, inActions)
			}
		}
		if (vGame != null) {
			SidePanels(vPanels, vPanelWidth, vPanelPx, vGame, inState, inActions)
		}
		inState.promotion?.let { PromotionDialog(it.color, inActions.onPromotion, inActions.onPromotionDismiss) }
	}
}

/**
 * Chargement de la partie (reprise après la mort du processus), ou son erreur avec « Réessayer ».
 */
@Composable
private fun LoadingOrError(inState: AnalysisUiState, inActions: AnalysisActions) {
	val vColors = ChessPlusTheme.colors
	Column(Modifier.fillMaxWidth().padding(ChessPlusTheme.spacing.space4), verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space3)) {
		val vError = inState.loadError
		if (vError == null) {
			Text(stringResource(R.string.analysis_loading), style = ChessPlusTheme.typography.body, color = vColors.inkMuted)
		} else {
			Text(chessComErrorText(vError), style = ChessPlusTheme.typography.small, color = vColors.danger)
			SecondaryButton(stringResource(R.string.analysis_retry), inActions.onReload, inIcon = R.drawable.ic_ln_replay)
		}
	}
}

/**
 * Barre d'évaluation et échiquier côte à côte : l'échiquier carré prend toute la largeur restante,
 * la barre prend exactement sa hauteur.
 */
@Composable
private fun BoardWithEvalBar(inEvalBar: @Composable () -> Unit, inBoard: @Composable () -> Unit) {
	Layout(
		contents = listOf(inEvalBar, inBoard),
		modifier = Modifier.fillMaxWidth().padding(horizontal = kBoardGap),
	) { (vBarMeasurables, vBoardMeasurables), inConstraints ->
		val vBarWidth = kEvalBarWidth.roundToPx()
		val vGap = kBoardGap.roundToPx()
		val vBoardSize = inConstraints.maxWidth - vBarWidth - vGap
		val vBoard = vBoardMeasurables.first().measure(Constraints.fixed(vBoardSize, vBoardSize))
		val vBar = vBarMeasurables.first().measure(Constraints.fixed(vBarWidth, vBoardSize))
		layout(inConstraints.maxWidth, vBoardSize) {
			vBar.place(0, 0)
			vBoard.place(vBarWidth + vGap, 0)
		}
	}
}

/**
 * Bandeau d'un joueur : carré de son camp, titre, pseudo, classement, temps restant ; la pendule du
 * camp au trait est mise en avant (`accentSoft`, `accent`).
 */
@Composable
private fun PlayerBar(inPlayer: Player, inWhite: Boolean, inClock: String?, inToMove: Boolean) {
	val vColors = ChessPlusTheme.colors
	Row(
		Modifier.fillMaxWidth().heightIn(min = kPlayerBarHeight).padding(horizontal = ChessPlusTheme.spacing.space4),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2),
	) {
		SideSquare(inWhite, 12.dp)
		inPlayer.title?.let { Tag(it) }
		Text(inPlayer.name, style = ChessPlusTheme.typography.headingSmall, color = vColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
		inPlayer.rating?.let { Text("$it", style = ChessPlusTheme.typography.movesSmall, color = vColors.inkMuted, maxLines = 1) }
		Spacer(Modifier.weight(1f))
		inClock?.let {
			Chip(
				it,
				inIcon = R.drawable.ic_ln_clock,
				inIconTint = if (inToMove) vColors.accent else vColors.ink,
				inTextColor = if (inToMove) vColors.accent else vColors.ink,
				inBackground = if (inToMove) vColors.accentSoft else vColors.surfaceRaised,
			)
		}
	}
}

/**
 * Écran principal sous l'échiquier : commentaire du coup affiché, carte de la variante (ou le rappel
 * qu'on peut en ouvrir une), accès à « Réessayer tes erreurs ». Le bilan et les coups sont dans les volets.
 */
@Composable
private fun MainList(inGame: Game, inState: AnalysisUiState, inActions: AnalysisActions, inModifier: Modifier) {
	val vReview = inState.review
	val vShown = inState.shownGame ?: inGame
	val vShownReview = inState.shownReview
	// Commentaire du coup affiché, une fois ce coup classé (variante analysée jusque-là).
	val vComment = remember(vShown, vShownReview, inState.selectedPly) {
		vShownReview?.takeIf { it.moves.size >= inState.selectedPly }?.let { MoveComments.of(vShown, inState.shownAnalysis, it, inState.selectedPly) }
	}
	val vVariant = inState.variant
	// Erreurs du joueur à rejouer (camp de son pseudo, sinon celui vu en bas), et celles déjà retrouvées.
	val vUserWhite = Retry.userWhite(inGame, inState.username, inState.flipped)
	val vRetryItems = remember(vReview, vUserWhite) { vReview?.let { Retry.items(inGame, inState.analysis, it, vUserWhite) }.orEmpty().filter { it.moveIndex >= 1 } }
	LazyColumn(
		inModifier.fillMaxWidth(),
		contentPadding = PaddingValues(horizontal = ChessPlusTheme.spacing.space4, vertical = ChessPlusTheme.spacing.space3),
		verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2),
	) {
		// Commentaire touché : sa suite est jouée en variante, un coup par seconde.
		vComment?.let { vText -> item(key = "comment") { CommentCard(vText, inActions.onPlayLine.takeIf { inState.canExplore && vText.line != null }) } }
		if (vVariant != null) {
			item(key = "variant") { VariantCard(vVariant, inState, inActions) }
		} else if (inState.canExplore) {
			item(key = "explore") { Text(stringResource(R.string.analysis_variant_hint), style = ChessPlusTheme.typography.small, color = ChessPlusTheme.colors.inkMuted) }
		}
		if (vRetryItems.isNotEmpty()) {
			item(key = "retry") { RetryEntry(vRetryItems.size, vRetryItems.count { it.moveIndex in inState.solved }) { inActions.onRetry(vUserWhite) } }
		}
	}
}

/**
 * Ligne de coups numérotée (« 12. », coup des blancs, coup des noirs) : classification et évaluation de
 * chaque coup, coup affiché en `accentSoft` ; toucher un coup l'affiche.
 *
 * @param inNumber numéro du coup.
 * @param inMoves coups de la ligne, avec leur indice dans la partie.
 * @param inReview bilan qui classe les coups, ou null.
 * @param inAnalysis analyses des positions (évaluation après chaque coup).
 * @param inSelectedPly position affichée (-1 : aucune dans cette liste).
 * @param inOnSelectPly affichage de la position après un coup.
 */
@Composable
fun MoveRow(inNumber: Int, inMoves: List<Pair<Int, GameMove>>, inReview: GameReview?, inAnalysis: List<PositionAnalysis>, inSelectedPly: Int, inOnSelectPly: (Int) -> Unit) {
	Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space1)) {
		Text("$inNumber.", style = ChessPlusTheme.typography.movesSmall, color = ChessPlusTheme.colors.inkMuted, modifier = Modifier.width(32.dp))
		for (vWhiteSide in listOf(true, false)) {
			val vMove = inMoves.firstOrNull { it.second.isWhite == vWhiteSide }
			MoveCell(
				inSan = vMove?.second?.san ?: if (vWhiteSide) "…" else "",
				inClass = vMove?.let { inReview?.moves?.getOrNull(it.first)?.moveClass },
				inEval = vMove?.let { inAnalysis.getOrNull(it.first + 1)?.score?.let { vScore -> formatScore(vScore, 1) } },
				inSelected = vMove != null && vMove.first + 1 == inSelectedPly,
				inOnClick = vMove?.let { { inOnSelectPly(it.first + 1) } },
				inModifier = Modifier.weight(1f),
			)
		}
	}
}

/**
 * Barre du bas, à portée de pouce : progression de l'analyse ou erreur du moteur, puis le coup
 * affiché et les quatre boutons de navigation de la revue de solution (début, précédent, suivant, fin).
 */
@Composable
private fun BottomBar(inGame: Game, inState: AnalysisUiState, inActions: AnalysisActions) {
	val vColors = ChessPlusTheme.colors
	val vPly = inState.selectedPly
	val vCount = inGame.moves.size
	// Dans une variante, la navigation va de l'embranchement à son dernier coup.
	val vVariant = inState.variant
	val vFirst = vVariant?.branchPly ?: 0
	Column(
		Modifier
			.fillMaxWidth()
			.background(vColors.surface)
			.navigationBarsPadding()
			.padding(horizontal = ChessPlusTheme.spacing.space4, vertical = ChessPlusTheme.spacing.space3),
		verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space3),
	) {
		val vError = inState.engineError
		when {
			inState.analyzing -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
				// Passe rapide (positions analysées), puis affinage (positions affinées hors théorie).
				val vRefining = inState.pass == AnalysisPass.Refine
				val vDone = if (vRefining) inState.refined else inState.analysis.size
				val vTotal = if (vRefining) inState.refineTotal else inState.positionCount
				Row(verticalAlignment = Alignment.CenterVertically) {
					Text(stringResource(if (vRefining) R.string.analysis_refining else R.string.analysis_running), style = ChessPlusTheme.typography.small, color = vColors.inkMuted, modifier = Modifier.weight(1f))
					Text("$vDone/$vTotal", style = ChessPlusTheme.typography.movesSmall, color = vColors.ink)
				}
				ProgressBar(if (vTotal == 0) 0f else vDone.toFloat() / vTotal)
			}
			vError != null -> Column(verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
				Text(
					stringResource(if (vError == EngineError.Unavailable) R.string.analysis_engine_unavailable else R.string.analysis_engine_failed),
					style = ChessPlusTheme.typography.small,
					color = vColors.danger,
				)
				if (vError == EngineError.Failed) {
					PrimaryButton(stringResource(R.string.analysis_reanalyze), inActions.onAnalyze, Modifier.fillMaxWidth())
				}
			}
			vVariant != null -> SecondaryButton(stringResource(R.string.analysis_variant_exit), inActions.onExitVariant, Modifier.fillMaxWidth(), inIcon = R.drawable.ic_ln_back)
			// Analyse jamais faite, ou arrêtée avant la fin de l'affinage (bilan provisoire).
			!inState.analysisComplete || inState.provisional -> PrimaryButton(stringResource(R.string.analysis_analyze), inActions.onAnalyze, Modifier.fillMaxWidth())
		}
		Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
			Column(Modifier.weight(1f)) {
				Text(
					when {
						vVariant != null -> stringResource(R.string.analysis_variant_move, vPly - vVariant.branchPly, vCount - vVariant.branchPly)
						vPly == 0 -> stringResource(R.string.analysis_start)
						else -> stringResource(R.string.analysis_move_of, vPly, vCount)
					},
					style = ChessPlusTheme.typography.small,
					color = vColors.inkMuted,
					maxLines = 1,
				)
				Text(
					if (vPly == 0) "–" else MoveComments.numbered(if (vPly == 1) inGame.initialFen else inGame.moves[vPly - 2].fenAfter, listOf(inGame.moves[vPly - 1].san)),
					style = ChessPlusTheme.typography.moves,
					color = vColors.ink,
					maxLines = 1,
				)
			}
			IconButtonOutlined(R.drawable.ic_ln_first, stringResource(R.string.analysis_first), { inActions.onSelectPly(vFirst) }, inEnabled = vPly > vFirst)
			IconButtonOutlined(R.drawable.ic_ln_back, stringResource(R.string.analysis_previous), { inActions.onSelectPly(vPly - 1) }, inEnabled = vPly > vFirst)
			IconButtonOutlined(R.drawable.ic_ln_chevron, stringResource(R.string.analysis_next), { inActions.onSelectPly(vPly + 1) }, inEnabled = vPly < vCount)
			IconButtonOutlined(R.drawable.ic_ln_last, stringResource(R.string.analysis_last), { inActions.onSelectPly(vCount) }, inEnabled = vPly < vCount)
		}
	}
}

/**
 * Carte de la variante explorée : ses coups depuis l'embranchement (classification et évaluation de
 * chacun une fois analysé, coup affiché en `accentSoft`), l'analyse en cours ou l'erreur du moteur.
 */
@Composable
private fun VariantCard(inVariant: Variant, inState: AnalysisUiState, inActions: AnalysisActions) {
	val vColors = ChessPlusTheme.colors
	val vMoves = inVariant.game.moves.withIndex().drop(inVariant.branchPly)
	val vRows = vMoves.groupBy { (it.value.ply + 1) / 2 }.toList()
	SurfaceCard(inBorder = vColors.accent) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(R.string.analysis_variant_title), style = ChessPlusTheme.typography.heading, color = vColors.ink, modifier = Modifier.weight(1f))
			if (!inVariant.complete && !inState.variantError) {
				Text(stringResource(R.string.analysis_variant_running), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
			}
		}
		if (inState.variantError) {
			Text(stringResource(R.string.analysis_engine_failed), style = ChessPlusTheme.typography.small, color = vColors.danger)
		}
		Column(Modifier.padding(top = ChessPlusTheme.spacing.space2), verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space1)) {
			for ((vNumber, vRowMoves) in vRows) {
				MoveRow(vNumber, vRowMoves.map { it.index to it.value }, inVariant.review, inVariant.analysis, inState.selectedPly, inActions.onSelectPly)
			}
		}
	}
}

/**
 * Accès au mode « Mes erreurs » limité à la partie : tuile d'icône, nombre de positions et de
 * positions déjà retrouvées, chevron.
 */
@Composable
private fun RetryEntry(inCount: Int, inSolved: Int, inOnClick: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	ListGroup(
		inRows = listOf {
			ListRow(inOnClick = inOnClick, inMinHeight = 56.dp) {
				Box(Modifier.size(40.dp).clip(RoundedCornerShape(ChessPlusTheme.radius.radiusSm)).background(vColors.accentSoft), contentAlignment = Alignment.Center) {
					Icon(painterResource(R.drawable.ic_ln_analysis), contentDescription = null, tint = vColors.accent, modifier = Modifier.size(20.dp))
				}
				Column(Modifier.weight(1f)) {
					Text(stringResource(R.string.analysis_retry_title), style = ChessPlusTheme.typography.headingSmall, color = vColors.ink)
					Text(
						pluralStringResource(R.plurals.analysis_retry_count, inCount, inCount) +
							if (inSolved > 0) " · " + pluralStringResource(R.plurals.analysis_retry_solved, inSolved, inSolved) else "",
						style = ChessPlusTheme.typography.small,
						color = vColors.inkMuted,
					)
				}
				Icon(painterResource(R.drawable.ic_ln_chevron), contentDescription = null, tint = vColors.inkMuted, modifier = Modifier.size(20.dp))
			}
		},
	)
}
