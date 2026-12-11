package com.chessplus.app.analysis

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chessplus.analysis.chesscom.ArchiveGame
import com.chessplus.app.R
import com.chessplus.app.ui.components.Chip
import com.chessplus.app.ui.components.FloatingNavBar
import com.chessplus.app.ui.components.GhostButton
import com.chessplus.app.ui.components.InputField
import com.chessplus.app.ui.components.ListGroup
import com.chessplus.app.ui.components.ListRow
import com.chessplus.app.ui.components.NavTab
import com.chessplus.app.ui.components.Overline
import com.chessplus.app.ui.components.PageTitle
import com.chessplus.app.ui.components.PlainIconButton
import com.chessplus.app.ui.components.PrimaryButton
import com.chessplus.app.ui.components.ProgressBar
import com.chessplus.app.ui.components.SecondaryButton
import com.chessplus.app.ui.components.Section
import com.chessplus.app.ui.components.SurfaceCard
import com.chessplus.app.stats.percent
import com.chessplus.app.ui.theme.ChessPlusTheme
import com.chessplus.core.chesscom.GameKind
import com.chessplus.data.analysis.AnalyzedGameSummary
import java.util.Locale

/** Écart entre les sections de l'écran (space-6). */
private val kSectionGap = 24.dp

/** Nombre de lignes fantômes pendant le chargement des dernières parties. */
private const val kSkeletonRows = 4

/** Hauteur d'une ligne de partie. */
private val kGameRowHeight = 64.dp

/**
 * Actions de l'onglet Analyse.
 *
 * @property onRefreshRecent rechargement des dernières parties.
 * @property onSaveUsername enregistrement du pseudo (carte du premier lancement).
 * @property onInputChange saisie du lien ou du numéro modifiée.
 * @property onLoad ouverture de la partie saisie.
 * @property onOpenRecent ouverture d'une des dernières parties.
 * @property onOpenAnalyzed ouverture d'une partie déjà analysée.
 * @property onTab changement d'onglet.
 * @property onEnqueue ajout d'une des dernières parties à la file d'analyse.
 * @property onEnqueueAll ajout de toutes les dernières parties non analysées à la file.
 * @property onDequeue retrait d'une partie en attente.
 * @property onStopQueue arrêt de la file.
 * @property onDismissQueueError message d'erreur du moteur refermé.
 */
data class AnalysisHomeActions(
	val onRefreshRecent: () -> Unit,
	val onSaveUsername: (String) -> Unit,
	val onInputChange: (String) -> Unit,
	val onLoad: () -> Unit,
	val onOpenRecent: (ArchiveGame) -> Unit,
	val onOpenAnalyzed: (AnalyzedGameSummary) -> Unit,
	val onTab: (NavTab) -> Unit,
	val onEnqueue: (ArchiveGame) -> Unit = {},
	val onEnqueueAll: () -> Unit = {},
	val onDequeue: (Long) -> Unit = {},
	val onStopQueue: () -> Unit = {},
	val onDismissQueueError: () -> Unit = {},
)

/**
 * Onglet Analyse : branche le ViewModel sur le contenu ; [inOnOpen] ouvre l'écran d'analyse d'une partie.
 */
@Composable
fun AnalysisHomeScreen(inViewModel: AnalysisHomeViewModel, inOnOpen: (Long, GameKind?) -> Unit, inOnTab: (NavTab) -> Unit) {
	val vState by inViewModel.state.collectAsStateWithLifecycle()
	// Autorisation des notifications demandée au premier ajout à la file (avancement, fin des analyses).
	val vContext = LocalContext.current
	var vAsked by rememberSaveable { mutableStateOf(false) }
	val vPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
	val vAskNotifications = {
		if (!vAsked && vContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
			vAsked = true
			vPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
		}
	}
	AnalysisHomeContent(
		vState,
		System.currentTimeMillis(),
		AnalysisHomeActions(
			onRefreshRecent = inViewModel::refreshRecent,
			onSaveUsername = inViewModel::saveUsername,
			onInputChange = inViewModel::onInputChange,
			onLoad = { inViewModel.load(inOnOpen) },
			onOpenRecent = { inViewModel.openRecent(it, inOnOpen) },
			onOpenAnalyzed = { inOnOpen(it.id, gameKindOf(it.url)) },
			onTab = inOnTab,
			onEnqueue = { vAskNotifications(); inViewModel.enqueue(it) },
			onEnqueueAll = { vAskNotifications(); inViewModel.enqueueAll() },
			onDequeue = inViewModel::dequeue,
			onStopQueue = inViewModel::stopQueue,
			onDismissQueueError = inViewModel::clearQueueError,
		),
	)
}

/**
 * Contenu de l'onglet Analyse, sans état métier (prévisualisable) : carte de la file d'analyse en
 * arrière-plan pendant son travail, dernières parties du joueur (ou la carte qui demande son pseudo),
 * autre partie par lien ou numéro, puis les autres parties analysées.
 *
 * @param inState état de l'écran.
 * @param inNowMs heure actuelle (millisecondes), pour l'ancienneté des parties.
 * @param inActions actions.
 */
@Composable
fun AnalysisHomeContent(inState: AnalysisHomeUiState, inNowMs: Long, inActions: AnalysisHomeActions) {
	val vColors = ChessPlusTheme.colors
	Column(Modifier.fillMaxSize().background(vColors.surface).statusBarsPadding()) {
		Column(
			Modifier
				.weight(1f)
				.verticalScroll(rememberScrollState())
				.padding(horizontal = ChessPlusTheme.spacing.space4)
				.padding(top = ChessPlusTheme.spacing.space2, bottom = ChessPlusTheme.spacing.space4),
			verticalArrangement = Arrangement.spacedBy(kSectionGap),
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				PageTitle(stringResource(R.string.analysis_tab), Modifier.weight(1f))
				if (inState.username.isNotEmpty()) {
					Chip(inState.username, inIcon = R.drawable.ic_ln_user)
				}
			}
			val vQueueError = inState.queue.error
			if (inState.queue.active) {
				QueueCard(inState.queue, inActions.onStopQueue)
			} else if (vQueueError != null) {
				QueueErrorCard(vQueueError, inActions.onDismissQueueError)
			}
			if (inState.username.isEmpty()) {
				UsernameCard(inActions.onSaveUsername)
			} else {
				RecentGamesSection(inState, inNowMs, inActions)
			}
			Section(stringResource(R.string.analysis_other)) { LinkSearch(inState, inActions) }
			// Parties analysées qui ne sont pas déjà dans la liste des dernières parties.
			val vRecentIds = inState.recentGames.map { it.id }.toSet()
			val vOthers = inState.analyzed.filter { it.id !in vRecentIds }
			if (vOthers.isNotEmpty()) {
				Section(stringResource(R.string.analysis_analyzed)) {
					ListGroup(inRows = vOthers.map { vGame -> { AnalyzedRow(vGame, inState.username) { inActions.onOpenAnalyzed(vGame) } } })
				}
			}
		}
		FloatingNavBar(NavTab.Analysis, inActions.onTab)
	}
}

/**
 * Carte de la file d'analyse en arrière-plan : partie en cours et rang dans la série, avancement de la
 * série, rappel que les puzzles restent jouables, bouton « Arrêter ».
 */
@Composable
private fun QueueCard(inQueue: AnalysisQueueState, inOnStop: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	val vGame = inQueue.current?.game
	SurfaceCard {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Text(stringResource(R.string.queue_card_title), style = ChessPlusTheme.typography.heading, color = vColors.ink, modifier = Modifier.weight(1f))
			Text(percent(inQueue.fraction), style = ChessPlusTheme.typography.moves, color = vColors.ink)
		}
		val vTotal = inQueue.batchTotal.coerceAtLeast(1)
		Text(
			vGame?.let { stringResource(R.string.queue_card_text, (inQueue.batchDone + 1).coerceAtMost(vTotal), vTotal, "${it.white.name} – ${it.black.name}") }
				?: stringResource(R.string.queue_progress_waiting),
			style = ChessPlusTheme.typography.small,
			color = vColors.inkMuted,
			maxLines = 1,
			overflow = TextOverflow.Ellipsis,
			modifier = Modifier.padding(top = ChessPlusTheme.spacing.space1),
		)
		ProgressBar(inQueue.fraction, Modifier.padding(vertical = ChessPlusTheme.spacing.space3))
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space3)) {
			Text(stringResource(R.string.queue_card_tip), style = ChessPlusTheme.typography.small, color = vColors.inkMuted, modifier = Modifier.weight(1f))
			SecondaryButton(stringResource(R.string.queue_stop), inOnStop, inIcon = R.drawable.ic_ln_close)
		}
	}
}

/**
 * Message d'erreur du moteur qui a arrêté la file, refermable.
 */
@Composable
private fun QueueErrorCard(inError: EngineError, inOnDismiss: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	SurfaceCard {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
			Text(
				stringResource(if (inError == EngineError.Unavailable) R.string.analysis_engine_unavailable else R.string.analysis_engine_failed),
				style = ChessPlusTheme.typography.small,
				color = vColors.danger,
				modifier = Modifier.weight(1f),
			)
			PlainIconButton(R.drawable.ic_ln_close, stringResource(R.string.queue_dismiss), inOnDismiss)
		}
	}
}

/**
 * Carte du premier usage : le pseudo Chess.com, pour afficher les dernières parties (bouton
 * principal de l'écran).
 */
@Composable
private fun UsernameCard(inOnSave: (String) -> Unit) {
	val vColors = ChessPlusTheme.colors
	var vName by rememberSaveable { mutableStateOf("") }
	val vSave = { inOnSave(vName) }
	SurfaceCard {
		Text(stringResource(R.string.analysis_username_title), style = ChessPlusTheme.typography.heading, color = vColors.ink)
		Text(stringResource(R.string.analysis_username_detail), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
		Box(Modifier.padding(top = ChessPlusTheme.spacing.space3)) {
			InputField(vName, { vName = it }, stringResource(R.string.analysis_username_hint), inImeAction = ImeAction.Go, inOnAction = vSave)
		}
		PrimaryButton(stringResource(R.string.analysis_username_save), vSave, Modifier.fillMaxWidth().padding(top = ChessPlusTheme.spacing.space3), inEnabled = vName.isNotBlank())
	}
}

/**
 * Dernières parties du joueur : en-tête avec actualisation, puis la liste, des lignes fantômes
 * pendant le chargement, ou l'erreur avec « Réessayer ».
 */
@Composable
private fun RecentGamesSection(inState: AnalysisHomeUiState, inNowMs: Long, inActions: AnalysisHomeActions) {
	val vColors = ChessPlusTheme.colors
	Column(verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space1)) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Overline(stringResource(R.string.analysis_recent), Modifier.weight(1f))
			if (inState.toAnalyze.isNotEmpty()) {
				GhostButton(stringResource(R.string.queue_all), inActions.onEnqueueAll)
			}
			PlainIconButton(R.drawable.ic_ln_replay, stringResource(R.string.analysis_refresh), inActions.onRefreshRecent)
		}
		val vError = inState.recentError
		when {
			inState.recentLoading && inState.recentGames.isEmpty() -> ListGroup(inRows = List(kSkeletonRows) { { SkeletonRow() } })
			vError != null && inState.recentGames.isEmpty() -> SurfaceCard {
				Text(errorText(vError), style = ChessPlusTheme.typography.small, color = vColors.danger)
				SecondaryButton(stringResource(R.string.analysis_retry), inActions.onRefreshRecent, Modifier.padding(top = ChessPlusTheme.spacing.space3), inIcon = R.drawable.ic_ln_replay)
			}
			inState.recentGames.isEmpty() -> ListGroup(
				inRows = listOf {
					ListRow { Text(stringResource(R.string.analysis_recent_empty), style = ChessPlusTheme.typography.small, color = vColors.inkMuted) }
				},
			)
			else -> {
				vError?.let { Text(errorText(it), style = ChessPlusTheme.typography.small, color = vColors.danger) }
				val vAnalyzed = inState.analyzed.associateBy { it.id }
				ListGroup(inRows = inState.recentGames.map { vGame -> { RecentRow(vGame, inState.username, inNowMs, vAnalyzed[vGame.id], inState.queue, inActions) } })
			}
		}
	}
}

/**
 * Ligne d'une des dernières parties, du point de vue du joueur : issue dans une tuile, adversaire et
 * son classement, cadence et ancienneté ; à droite, la précision du joueur si la partie est déjà
 * analysée, son avancement si elle est en cours d'analyse, une horloge (qui la retire) si elle est en
 * attente, sinon un « plus » qui l'ajoute à la file.
 */
@Composable
private fun RecentRow(inGame: ArchiveGame, inUsername: String, inNowMs: Long, inAnalyzed: AnalyzedGameSummary?, inQueue: AnalysisQueueState, inActions: AnalysisHomeActions) {
	val vColors = ChessPlusTheme.colors
	val vBlack = inGame.isBlack(inUsername)
	val vOpponent = if (vBlack) inGame.white else inGame.black
	val vCurrent = inQueue.current?.takeIf { it.game.id == inGame.id }
	ListRow(inOnClick = { inActions.onOpenRecent(inGame) }, inMinHeight = kGameRowHeight) {
		ResultTile(outcome(inGame.result, vBlack))
		Column(Modifier.weight(1f)) {
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
				// Carré du camp de l'adversaire.
				SideSquare(vBlack)
				Text(vOpponent.name, style = ChessPlusTheme.typography.body, color = vColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
				vOpponent.rating?.let { Text("$it", style = ChessPlusTheme.typography.movesSmall, color = vColors.inkMuted, maxLines = 1) }
			}
			Text(
				listOf(timeClassText(inGame.timeClass), timeControlText(inGame.timeControl), elapsedText(inGame.endTime * 1000, inNowMs)).joinToString(" · "),
				style = ChessPlusTheme.typography.small,
				color = vColors.inkMuted,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
			)
		}
		if (inAnalyzed != null) {
			val vAccuracy = if (vBlack) inAnalyzed.blackAccuracy else inAnalyzed.whiteAccuracy
			// Déjà analysée : coche `accent` et précision du joueur.
			Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space1)) {
				Icon(painterResource(R.drawable.ic_ln_check), contentDescription = stringResource(R.string.analysis_analyzed_mark), tint = vColors.accent, modifier = Modifier.size(16.dp))
				Text(vAccuracy?.let(::formatAccuracy) ?: "–", style = ChessPlusTheme.typography.moves, color = vColors.ink)
			}
		} else if (vCurrent != null) {
			// En cours d'analyse : avancement de la partie en `accent`.
			Text(percent(vCurrent.fraction), style = ChessPlusTheme.typography.movesSmall, color = vColors.accent, modifier = Modifier.padding(end = ChessPlusTheme.spacing.space2))
		} else if (inQueue.pending.any { it.id == inGame.id }) {
			PlainIconButton(R.drawable.ic_ln_clock, stringResource(R.string.queue_remove), { inActions.onDequeue(inGame.id) })
		} else {
			PlainIconButton(R.drawable.ic_ln_plus, stringResource(R.string.queue_add), { inActions.onEnqueue(inGame) })
		}
	}
}

/**
 * Issue d'une partie pour un joueur.
 */
enum class Outcome {
	/** Gain. */
	Win,

	/** Perte. */
	Loss,

	/** Nulle. */
	Draw,

	/** Inconnue (joueur absent de la partie, résultat inconnu). */
	Unknown,
}

/**
 * Issue d'une partie (« 1-0 », « 0-1 », « 1/2-1/2 ») du point de vue d'un camp ([inBlack] pour les noirs).
 */
fun outcome(inResult: String, inBlack: Boolean): Outcome = when (inResult) {
	"1-0" -> if (inBlack) Outcome.Loss else Outcome.Win
	"0-1" -> if (inBlack) Outcome.Win else Outcome.Loss
	"1/2-1/2" -> Outcome.Draw
	else -> Outcome.Unknown
}

/**
 * Tuile de l'issue d'une partie : gain en `success`, perte en `danger`, nulle neutre.
 */
@Composable
private fun ResultTile(inOutcome: Outcome) {
	val vColors = ChessPlusTheme.colors
	val (vText, vColor) = when (inOutcome) {
		Outcome.Win -> stringResource(R.string.analysis_win) to vColors.success
		Outcome.Loss -> stringResource(R.string.analysis_loss) to vColors.danger
		Outcome.Draw -> stringResource(R.string.analysis_draw) to vColors.inkMuted
		Outcome.Unknown -> "–" to vColors.inkMuted
	}
	Box(
		Modifier.size(width = 56.dp, height = 40.dp).clip(RoundedCornerShape(ChessPlusTheme.radius.radiusSm)).background(vColors.surfaceSunken),
		contentAlignment = Alignment.Center,
	) {
		Text(vText.uppercase(Locale.FRANCE), style = ChessPlusTheme.typography.tag, color = vColor, maxLines = 1)
	}
}

/**
 * Ligne fantôme pendant le chargement : formes `surfaceSunken` qui pulsent doucement.
 */
@Composable
private fun SkeletonRow() {
	val vColors = ChessPlusTheme.colors
	val vPulse by rememberInfiniteTransition(label = "chargement").animateFloat(0.55f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulsation")
	ListRow(Modifier.graphicsLayer { alpha = vPulse }, inMinHeight = kGameRowHeight) {
		Box(Modifier.size(width = 56.dp, height = 40.dp).clip(RoundedCornerShape(ChessPlusTheme.radius.radiusSm)).background(vColors.surfaceSunken))
		Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
			Box(Modifier.width(140.dp).height(12.dp).clip(RoundedCornerShape(ChessPlusTheme.radius.radiusXs)).background(vColors.surfaceSunken))
			Box(Modifier.width(96.dp).height(10.dp).clip(RoundedCornerShape(ChessPlusTheme.radius.radiusXs)).background(vColors.surfaceSunken))
		}
	}
}

/**
 * Recherche secondaire : lien ou numéro d'une partie, bouton secondaire, erreur, rappel du partage.
 */
@Composable
private fun LinkSearch(inState: AnalysisHomeUiState, inActions: AnalysisHomeActions) {
	val vColors = ChessPlusTheme.colors
	Column(verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
			InputField(
				inState.input,
				inActions.onInputChange,
				stringResource(R.string.analysis_link_hint),
				Modifier.weight(1f),
				inImeAction = ImeAction.Go,
				inOnAction = inActions.onLoad,
				inKeyboardType = KeyboardType.Uri,
			)
			SecondaryButton(if (inState.loading) "…" else stringResource(R.string.analysis_link_go), inActions.onLoad, inEnabled = !inState.loading && inState.input.isNotBlank())
		}
		inState.linkError?.let { Text(errorText(it), style = ChessPlusTheme.typography.small, color = vColors.danger) }
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
			Icon(painterResource(R.drawable.ic_ln_share), contentDescription = null, tint = vColors.inkMuted, modifier = Modifier.size(16.dp))
			Text(stringResource(R.string.analysis_share_tip), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
		}
	}
}

/**
 * Ligne d'une partie analysée (hors dernières parties) : issue pour le joueur, joueurs, date et
 * cadence, précisions en mono.
 */
@Composable
private fun AnalyzedRow(inGame: AnalyzedGameSummary, inUsername: String, inOnClick: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	val vUserWhite = inUsername.isNotBlank() && inGame.white.name.equals(inUsername, ignoreCase = true)
	val vUserBlack = inUsername.isNotBlank() && inGame.black.name.equals(inUsername, ignoreCase = true)
	ListRow(inOnClick = inOnClick, inMinHeight = kGameRowHeight) {
		ResultTile(if (vUserWhite || vUserBlack) outcome(inGame.result, vUserBlack) else if (inGame.result == "1/2-1/2") Outcome.Draw else Outcome.Unknown)
		Column(Modifier.weight(1f)) {
			for ((vPlayer, vWhite) in listOf(inGame.white to true, inGame.black to false)) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					SideSquare(vWhite)
					Text(vPlayer.name, style = ChessPlusTheme.typography.body, color = vColors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
				}
			}
			Text(
				listOfNotNull(inGame.date?.let(::formatGameDate), inGame.timeControl?.let { timeControlText(it) }).joinToString(" · "),
				style = ChessPlusTheme.typography.small,
				color = vColors.inkMuted,
				maxLines = 1,
			)
		}
		Column(horizontalAlignment = Alignment.End) {
			Text(inGame.whiteAccuracy?.let(::formatAccuracy) ?: "–", style = ChessPlusTheme.typography.movesSmall, color = if (vUserWhite) vColors.ink else vColors.inkMuted)
			Text(inGame.blackAccuracy?.let(::formatAccuracy) ?: "–", style = ChessPlusTheme.typography.movesSmall, color = if (vUserBlack) vColors.ink else vColors.inkMuted)
		}
	}
}

/**
 * Texte d'une erreur de l'onglet Analyse.
 */
@Composable
private fun errorText(inError: AnalysisHomeError): String = when (inError) {
	AnalysisHomeError.InvalidLink -> stringResource(R.string.analysis_error_link)
	AnalysisHomeError.UnreadableGame -> stringResource(R.string.analysis_error_game)
	is AnalysisHomeError.ChessCom -> chessComErrorText(inError.error)
}
