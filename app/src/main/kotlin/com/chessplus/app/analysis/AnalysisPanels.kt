package com.chessplus.app.analysis

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.chessplus.analysis.game.Game
import com.chessplus.app.R
import com.chessplus.app.ui.components.Overline
import com.chessplus.app.ui.components.Section
import com.chessplus.app.ui.components.Tag
import com.chessplus.app.ui.theme.ChessPlusTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** Part de la largeur de l'écran couverte par un volet. */
const val kPanelRatio = 0.8f

/** Ouverture au-delà de laquelle un volet lâché s'ouvre entièrement (sinon il se referme). */
private const val kOpenThreshold = 0.3f

/** Durée de l'ouverture ou de la fermeture d'un volet. */
private const val kPanelMs = 240

/** Opacité maximale du voile posé sur l'écran derrière un volet. */
private const val kScrimAlpha = 0.4f

/**
 * Volet latéral de l'écran d'analyse.
 */
enum class AnalysisPanel {
	/** Bilan, à gauche (balayage vers la droite). */
	Review,

	/** Coups de la partie, à droite (balayage vers la gauche). */
	Moves,
}

/**
 * Ouverture des deux volets, de 0 (fermé) à 1 (ouvert) : suit le doigt pendant un balayage, puis
 * s'ouvre ou se referme entièrement au lâcher. Un seul volet est ouvert à la fois.
 *
 * @param inInitial volet ouvert au départ (captures d'écran), ou null.
 */
@Stable
class SidePanelsState(inInitial: AnalysisPanel? = null) {
	/** Ouverture du volet Bilan, à gauche. */
	var review by mutableFloatStateOf(if (inInitial == AnalysisPanel.Review) 1f else 0f)
		private set

	/** Ouverture du volet Coups, à droite. */
	var moves by mutableFloatStateOf(if (inInitial == AnalysisPanel.Moves) 1f else 0f)
		private set

	/** Ouverture du volet le plus ouvert. */
	val opening: Float
		get() = max(review, moves)

	/**
	 * Suit un balayage de [inDelta] largeurs de volet (positif : vers la droite). Volets fermés : vers la
	 * droite ouvre le Bilan, vers la gauche les Coups ; un volet ouvert se referme dans l'autre sens.
	 */
	fun drag(inDelta: Float) {
		if (moves == 0f && (review > 0f || inDelta > 0f)) {
			review = (review + inDelta).coerceIn(0f, 1f)
		} else if (review == 0f) {
			moves = (moves - inDelta).coerceIn(0f, 1f)
		}
	}

	/**
	 * Lâcher du balayage : le volet entamé s'ouvre entièrement ou se referme.
	 */
	suspend fun settle() {
		animateTo(if (review > kOpenThreshold) 1f else 0f, if (moves > kOpenThreshold) 1f else 0f)
	}

	/**
	 * Referme les volets.
	 */
	suspend fun close() {
		animateTo(0f, 0f)
	}

	/**
	 * Anime les deux ouvertures vers leurs cibles.
	 */
	private suspend fun animateTo(inReview: Float, inMoves: Float) {
		animate(review, inReview, animationSpec = tween(kPanelMs)) { vValue, _ -> review = vValue }
		animate(moves, inMoves, animationSpec = tween(kPanelMs)) { vValue, _ -> moves = vValue }
	}
}

/**
 * Geste de balayage horizontal qui ouvre et referme les volets ([inPanelPx] : largeur d'un volet en pixels).
 */
fun Modifier.panelSwipe(inState: SidePanelsState, inScope: CoroutineScope, inPanelPx: Float): Modifier = pointerInput(inState, inPanelPx) {
	detectHorizontalDragGestures(
		onDragEnd = { inScope.launch { inState.settle() } },
		onDragCancel = { inScope.launch { inState.settle() } },
	) { vChange, vDelta ->
		vChange.consume()
		inState.drag(vDelta / inPanelPx)
	}
}

/**
 * Les deux volets de l'écran d'analyse, par-dessus l'écran (voile qui s'assombrit avec l'ouverture ;
 * le toucher ou le retour referme) : le Bilan glisse depuis la gauche, les Coups depuis la droite, sur
 * [inWidth] de large. Le graphique d'évaluation figure dans les deux, pour suivre la partie. Toucher un
 * coup ou un point du graphique affiche la position et referme le volet.
 */
@Composable
fun BoxScope.SidePanels(inState: SidePanelsState, inWidth: Dp, inPanelPx: Float, inGame: Game, inAnalysis: AnalysisUiState, inActions: AnalysisActions) {
	val vColors = ChessPlusTheme.colors
	val vScope = rememberCoroutineScope()
	val vOpening = inState.opening
	if (LocalOnBackPressedDispatcherOwner.current != null) {
		BackHandler(enabled = vOpening > 0f) { vScope.launch { inState.close() } }
	}
	if (vOpening <= 0f) return
	val vSwipe = Modifier.panelSwipe(inState, vScope, inPanelPx)
	// Coup ou point du graphique touché dans un volet : position affichée et volet refermé.
	val vActions = inActions.copy(
		onSelectGamePly = { vPly ->
			inActions.onSelectGamePly(vPly)
			vScope.launch { inState.close() }
		},
	)
	Box(
		Modifier
			.fillMaxSize()
			.background(vColors.ink.copy(alpha = kScrimAlpha * vOpening))
			.pointerInput(inState) { detectTapGestures { vScope.launch { inState.close() } } }
			.then(vSwipe),
	)
	if (inState.review > 0f) {
		PanelSurface(
			Modifier.align(Alignment.TopStart).offset { IntOffset(((inState.review - 1f) * inPanelPx).roundToInt(), 0) },
			inWidth,
			inRightEdge = true,
			inSwipe = vSwipe,
		) { ReviewPanel(inGame, inAnalysis, vActions) }
	}
	if (inState.moves > 0f) {
		PanelSurface(
			Modifier.align(Alignment.TopEnd).offset { IntOffset(((1f - inState.moves) * inPanelPx).roundToInt(), 0) },
			inWidth,
			inRightEdge = false,
			inSwipe = vSwipe,
		) { MovesPanel(inGame, inAnalysis, vActions) }
	}
}

/**
 * Fond d'un volet : `surface`, filet `line` sur le bord intérieur ([inRightEdge] : bord droit), marges
 * des barres du système.
 */
@Composable
private fun PanelSurface(inModifier: Modifier, inWidth: Dp, inRightEdge: Boolean, inSwipe: Modifier, inContent: @Composable () -> Unit) {
	val vColors = ChessPlusTheme.colors
	Box(
		inModifier
			.width(inWidth)
			.fillMaxHeight()
			.background(vColors.surface)
			.drawBehind {
				val vX = if (inRightEdge) size.width - 0.5f else 0.5f
				drawLine(vColors.line, Offset(vX, 0f), Offset(vX, size.height), strokeWidth = 1.dp.toPx())
			}
			.then(inSwipe)
			.statusBarsPadding()
			.navigationBarsPadding(),
	) { inContent() }
}

/**
 * Volet Bilan : ouverture, précisions et classements estimés, graphique d'évaluation, classifications ;
 * en attendant la fin de l'analyse, un message.
 */
@Composable
private fun ReviewPanel(inGame: Game, inState: AnalysisUiState, inActions: AnalysisActions) {
	val vColors = ChessPlusTheme.colors
	val vReview = inState.review
	Column(
		Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(ChessPlusTheme.spacing.space4),
		verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space3),
	) {
		Section(stringResource(if (inState.provisional) R.string.analysis_review_provisional else R.string.analysis_review)) {
			if (vReview == null) {
				Text(stringResource(R.string.analysis_panel_waiting), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
			} else {
				vReview.opening?.let { vOpening ->
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
						Tag(vOpening.eco)
						Text(vOpening.name, style = ChessPlusTheme.typography.small, color = vColors.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
					}
				}
				AccuracyTiles(inGame, vReview)
				EvalGraph(vReview, graphPly(inState), inActions.onSelectGamePly)
				ClassCounts(inGame, vReview)
			}
		}
	}
}

/**
 * Volet Coups : graphique d'évaluation, puis tous les coups de la partie (classification et évaluation
 * de chacun) ; le coup affiché reste visible.
 */
@Composable
private fun MovesPanel(inGame: Game, inState: AnalysisUiState, inActions: AnalysisActions) {
	val vReview = inState.review
	val vVariant = inState.variant
	val vListState = rememberLazyListState()
	val vRows = remember(inGame) { inGame.moves.withIndex().groupBy { (it.value.ply + 1) / 2 }.toList() }
	val vHeaderCount = if (vReview != null) 2 else 1
	LaunchedEffect(inState.selectedPly, vVariant) {
		val vPly = graphPly(inState)
		val vRow = vRows.indexOfFirst { (_, vMoves) -> vMoves.any { it.index + 1 == vPly } }
		if (vRow >= 0) vListState.animateScrollToItem((vHeaderCount + vRow - 2).coerceAtLeast(0))
	}
	LazyColumn(
		Modifier.fillMaxSize(),
		state = vListState,
		contentPadding = PaddingValues(ChessPlusTheme.spacing.space4),
		verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2),
	) {
		item(key = "title") { Overline(stringResource(R.string.analysis_moves)) }
		if (vReview != null) {
			item(key = "graph") { EvalGraph(vReview, graphPly(inState), inActions.onSelectGamePly) }
		}
		items(vRows, key = { "move-${it.first}" }) { (vNumber, vMoves) ->
			MoveRow(vNumber, vMoves.map { it.index to it.value }, inState.review, inState.analysis, if (vVariant == null) inState.selectedPly else -1, inActions.onSelectGamePly)
		}
	}
}

/**
 * Position de la partie à marquer sur le graphique et dans les coups : la position affichée, ou
 * l'embranchement pendant une variante.
 */
private fun graphPly(inState: AnalysisUiState): Int = inState.variant?.branchPly ?: inState.selectedPly
