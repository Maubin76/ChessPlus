package com.chessplus.app.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chessplus.analysis.review.AnalysisSpeed
import com.chessplus.app.OfflineBaseInfo
import com.chessplus.app.R
import com.chessplus.app.analysis.AutoAnalysis
import com.chessplus.app.analysis.EngineCheckUi
import com.chessplus.app.game.DailyDays
import com.chessplus.app.goal.DailyGoal
import com.chessplus.app.ui.board.PieceStyle
import com.chessplus.app.ui.board.rememberPiecePainter
import com.chessplus.app.ui.components.FloatingNavBar
import com.chessplus.app.ui.components.InputField
import com.chessplus.app.ui.components.LinkRow
import com.chessplus.app.ui.components.ListGroup
import com.chessplus.app.ui.components.ListRow
import com.chessplus.app.ui.components.NavTab
import com.chessplus.app.ui.components.PageTitle
import com.chessplus.app.ui.components.PrimaryButton
import com.chessplus.app.ui.components.RowTexts
import com.chessplus.app.ui.components.SecondaryButton
import com.chessplus.app.ui.components.Section
import com.chessplus.app.ui.components.SegmentedControl
import com.chessplus.app.ui.components.SurfaceCard
import com.chessplus.app.ui.components.ToggleRow
import com.chessplus.app.ui.components.formatRating
import com.chessplus.app.ui.components.kIconSize
import com.chessplus.app.ui.components.kThinSpace
import com.chessplus.app.ui.theme.BoardTheme
import com.chessplus.app.ui.theme.ChessPlusTheme
import com.chessplus.app.ui.theme.kLocalDarkTheme
import com.chessplus.core.model.Color as Side
import com.chessplus.core.model.Piece
import com.chessplus.core.model.PieceType
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Écart entre les sections de la page (maquette : 20 dp). */
private const val kSectionGap = 20

/** Octets par mégaoctet. */
private const val kBytesPerMegabyte = 1_000_000.0

/** Côté d'une case de l'aperçu des styles de pièces. */
private const val kPieceSampleSize = 32

/** Type MIME des sauvegardes (base SQLite). */
private const val kBackupMime = "application/vnd.sqlite3"

/** Début du nom de fichier proposé à l'export. */
private const val kBackupPrefix = "chessplus-progression-"

/** Extension du fichier exporté. */
private const val kBackupExtension = ".db"

/** Hauteur du bouton compact « Gérer ». */
private const val kCompactButtonHeight = 32

/** Libellé de chaque thème d'échiquier. */
private val kBoardLabels = mapOf(
	BoardTheme.Sage to R.string.set_board_sage,
	BoardTheme.Wood to R.string.set_board_wood,
	BoardTheme.Slate to R.string.set_board_slate,
	BoardTheme.Grey to R.string.set_board_grey,
)

/**
 * Boîte de dialogue ouverte depuis les réglages.
 */
private enum class SettingsDialog {
	/** Style des pièces. */
	Pieces,

	/** Objectif quotidien. */
	Goal,

	/** Heure du rappel. */
	ReminderTime,

	/** Base hors ligne. */
	Base,

	/** Pseudo Chess.com. */
	ChessComUsername,

	/** Heure de l'analyse automatique. */
	AutoAnalysisTime,

	/** Batterie minimale de l'analyse automatique. */
	AutoAnalysisBattery,
}

/**
 * Onglet Réglages : échiquier, puzzles, apparence, à propos.
 */
@Composable
fun SettingsScreen(
	inStore: SettingsStore,
	inVersion: String,
	inLoadBaseInfo: suspend () -> OfflineBaseInfo,
	inOnLevel: () -> Unit,
	inOnTab: (NavTab) -> Unit,
	inExport: suspend (OutputStream) -> Unit = {},
	inStageImport: suspend (InputStream) -> Boolean = { false },
	inRestart: () -> Unit = {},
	inCheckEngine: suspend () -> EngineCheckUi = { EngineCheckUi.Unavailable },
	inOnCheckUpdates: () -> Unit = {},
) {
	val vSettings by inStore.settings.collectAsStateWithLifecycle()
	val vScope = rememberCoroutineScope()
	// Essai du moteur : arrêté (et le moteur fermé) si l'écran est quitté pendant l'analyse.
	var vEngine by remember { mutableStateOf<EngineCheckUi>(EngineCheckUi.Idle) }
	val vOnEngineCheck: () -> Unit = {
		if (vEngine != EngineCheckUi.Running) {
			vEngine = EngineCheckUi.Running
			vScope.launch { vEngine = inCheckEngine() }
		}
	}
	var vBackupDialog by rememberSaveable { mutableStateOf<BackupDialog?>(null) }
	val vResolver = LocalContext.current.contentResolver
	val vExportedText = stringResource(R.string.set_export_done)
	val vExportFailedText = stringResource(R.string.set_export_failed)
	val vToastContext = LocalContext.current
	// Export : le joueur choisit où écrire le fichier ; import : il choisit le fichier, vérifié avant de redémarrer.
	val vExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(kBackupMime)) { inUri ->
		if (inUri != null) {
			vScope.launch {
				val vDone = runCatching { vResolver.openOutputStream(inUri)?.use { inExport(it) } != null }.getOrDefault(false)
				Toast.makeText(vToastContext, if (vDone) vExportedText else vExportFailedText, Toast.LENGTH_SHORT).show()
			}
		}
	}
	val vImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { inUri ->
		if (inUri != null) {
			vScope.launch {
				val vValid = runCatching { vResolver.openInputStream(inUri)?.let { inStageImport(it) } ?: false }.getOrDefault(false)
				if (vValid) inRestart() else vBackupDialog = BackupDialog.Invalid
			}
		}
	}
	var vBaseInfo by remember { mutableStateOf<OfflineBaseInfo?>(null) }
	LaunchedEffect(Unit) { vBaseInfo = inLoadBaseInfo() }
	val vContext = LocalContext.current
	// Activer le rappel demande d'abord l'autorisation d'envoyer des notifications ; refusée, le rappel reste désactivé.
	val vPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { inGranted ->
		if (inGranted) {
			inStore.update { it.copy(reminder = true) }
		}
	}
	val vNotificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
	val vOnReminderChange: (Boolean) -> Unit = { inOn ->
		if (inOn && vContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
			vPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
		} else {
			inStore.update { it.copy(reminder = inOn) }
		}
	}
	// Analyse automatique : l'autorisation « Alarmes et rappels » se donne dans un écran d'Android, relue au retour.
	var vAlarmsAllowed by remember { mutableStateOf(AutoAnalysis.canSchedule(vContext)) }
	LifecycleResumeEffect(Unit) {
		vAlarmsAllowed = AutoAnalysis.canSchedule(vContext)
		AutoAnalysis.schedule(vContext, inStore.settings.value)
		onPauseOrDispose {}
	}
	val vOpenAlarmSettings = {
		vContext.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, ("package:" + vContext.packageName).toUri()))
	}
	val vOnAutoAnalysisChange: (Boolean) -> Unit = { inOn ->
		inStore.update { it.copy(autoAnalysis = inOn) }
		when {
			!inOn -> Unit
			!AutoAnalysis.canSchedule(vContext) -> vOpenAlarmSettings()
			// Notification discrète au réveil : autorisation demandée, mais facultative.
			vContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED -> vNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
		}
	}
	SettingsContent(
		vSettings, inStore::update, inVersion, vBaseInfo, inOnLevel, inOnTab, vOnReminderChange,
		inOnExport = { vExportLauncher.launch(kBackupPrefix + DailyDays.keyOf(System.currentTimeMillis()) + kBackupExtension) },
		inOnImport = { vBackupDialog = BackupDialog.Confirm },
		inEngine = vEngine,
		inOnEngineCheck = vOnEngineCheck,
		inAlarmsAllowed = vAlarmsAllowed,
		inOnAutoAnalysisChange = vOnAutoAnalysisChange,
		inOnAllowAlarms = vOpenAlarmSettings,
		inOnCheckUpdates = inOnCheckUpdates,
	)
	when (vBackupDialog) {
		BackupDialog.Confirm -> ConfirmImportDialog({ vBackupDialog = null }) {
			vBackupDialog = null
			vImportLauncher.launch(arrayOf("*/*"))
		}
		BackupDialog.Invalid -> InfoDialog(stringResource(R.string.set_import_invalid_title), stringResource(R.string.set_import_invalid), inOnDismiss = { vBackupDialog = null })
		null -> Unit
	}
}

/**
 * Fenêtres de la sauvegarde de la progression.
 */
private enum class BackupDialog {
	/** Confirmation avant de choisir le fichier à importer. */
	Confirm,

	/** Fichier refusé. */
	Invalid,
}

/**
 * Confirmation avant un import : la progression actuelle sera remplacée et l'application redémarrera.
 */
@Composable
private fun ConfirmImportDialog(inOnCancel: () -> Unit, inOnConfirm: () -> Unit) {
	Dialog(onDismissRequest = inOnCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
		SurfaceCard(Modifier.padding(horizontal = ChessPlusTheme.spacing.space6)) {
			Text(stringResource(R.string.set_import_title), style = ChessPlusTheme.typography.heading, color = ChessPlusTheme.colors.ink)
			Text(stringResource(R.string.set_import_detail), style = ChessPlusTheme.typography.small, color = ChessPlusTheme.colors.inkMuted)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space4))
			Row(horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
				SecondaryButton(stringResource(R.string.set_cancel), inOnCancel, Modifier.weight(1f))
				PrimaryButton(stringResource(R.string.set_import_choose), inOnConfirm, Modifier.weight(1f))
			}
		}
	}
}

/**
 * Contenu des réglages, sans état métier (prévisualisable). [inBaseInfo] vaut null pendant la lecture de la base ;
 * [inEngine] est l'état de l'essai du moteur, lancé par [inOnEngineCheck] ; [inAlarmsAllowed] indique si
 * l'autorisation « Alarmes et rappels » de l'analyse automatique est accordée ([inOnAllowAlarms] ouvre son écran) ;
 * [inOnCheckUpdates] cherche une nouvelle version (« Vérifier maintenant »).
 */
@Composable
fun SettingsContent(
	inSettings: Settings,
	inOnUpdate: ((Settings) -> Settings) -> Unit,
	inVersion: String,
	inBaseInfo: OfflineBaseInfo?,
	inOnLevel: () -> Unit,
	inOnTab: (NavTab) -> Unit,
	inOnReminderChange: (Boolean) -> Unit = { inOn -> inOnUpdate { it.copy(reminder = inOn) } },
	inOnExport: () -> Unit = {},
	inOnImport: () -> Unit = {},
	inEngine: EngineCheckUi = EngineCheckUi.Idle,
	inOnEngineCheck: () -> Unit = {},
	inAlarmsAllowed: Boolean = true,
	inOnAutoAnalysisChange: (Boolean) -> Unit = { inOn -> inOnUpdate { it.copy(autoAnalysis = inOn) } },
	inOnAllowAlarms: () -> Unit = {},
	inOnCheckUpdates: () -> Unit = {},
) {
	val vColors = ChessPlusTheme.colors
	var vDialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
	Column(Modifier.fillMaxSize().background(vColors.surface).statusBarsPadding()) {
		Column(
			Modifier
				.weight(1f)
				.verticalScroll(rememberScrollState())
				.padding(horizontal = ChessPlusTheme.spacing.space4)
				.padding(top = ChessPlusTheme.spacing.space2, bottom = ChessPlusTheme.spacing.space4),
			verticalArrangement = Arrangement.spacedBy(kSectionGap.dp),
		) {
			PageTitle(stringResource(R.string.set_title))
			Section(stringResource(R.string.set_section_board)) {
				Row(horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
					for (vTheme in BoardTheme.entries) {
						BoardPreview(vTheme, vTheme == inSettings.boardTheme, Modifier.weight(1f)) { inOnUpdate { it.copy(boardTheme = vTheme) } }
					}
				}
				ListGroup(
					inRows = listOf(
						{ LinkRow(stringResource(R.string.set_pieces), pieceStyleLabel(inSettings.pieceStyle), { vDialog = SettingsDialog.Pieces }) },
						{ ToggleRow(stringResource(R.string.set_coordinates), null, inSettings.coordinates, { inOn -> inOnUpdate { it.copy(coordinates = inOn) } }) },
						{
							ToggleRow(
								stringResource(R.string.set_confirm), stringResource(R.string.set_confirm_detail), inSettings.confirmMoves,
								{ inOn -> inOnUpdate { it.copy(confirmMoves = inOn) } },
							)
						},
						{
							ToggleRow(
								stringResource(R.string.set_vibration), stringResource(R.string.set_vibration_detail), inSettings.vibration,
								{ inOn -> inOnUpdate { it.copy(vibration = inOn) } },
							)
						},
						{
							ToggleRow(
								stringResource(R.string.set_sounds), stringResource(R.string.set_sounds_detail), inSettings.sounds,
								{ inOn -> inOnUpdate { it.copy(sounds = inOn) } },
							)
						},
					),
				)
			}
			Section(stringResource(R.string.set_section_puzzles)) {
				SegmentedControl(
					listOf(stringResource(R.string.set_difficulty_easier), stringResource(R.string.set_difficulty_normal), stringResource(R.string.set_difficulty_harder)),
					inSettings.difficulty.ordinal,
				) { inIndex -> inOnUpdate { it.copy(difficulty = PuzzleDifficulty.entries[inIndex]) } }
				ListGroup(
					inRows = listOf(
						{
							ToggleRow(
								stringResource(R.string.set_auto_next), stringResource(R.string.set_auto_next_detail), inSettings.autoNext,
								{ inOn -> inOnUpdate { it.copy(autoNext = inOn) } },
							)
						},
						{ BaseRow(inBaseInfo) { vDialog = SettingsDialog.Base } },
						{ LinkRow(stringResource(R.string.set_level), null, inOnLevel, stringResource(R.string.set_level_detail)) },
					),
				)
			}
				Section(stringResource(R.string.set_section_goal)) {
				val vRows = mutableListOf<@Composable () -> Unit>(
					{ LinkRow(stringResource(R.string.set_goal), "${inSettings.dailyGoal}", { vDialog = SettingsDialog.Goal }) },
					{ ToggleRow(stringResource(R.string.set_reminder), stringResource(R.string.set_reminder_detail), inSettings.reminder, inOnReminderChange) },
				)
				if (inSettings.reminder) {
					vRows.add { LinkRow(stringResource(R.string.set_reminder_time), DailyGoal.formatTime(inSettings.reminderMinutes), { vDialog = SettingsDialog.ReminderTime }) }
				}
				ListGroup(inRows = vRows)
			}
			Section(stringResource(R.string.set_section_analysis)) {
				val vHasUsername = inSettings.chessComUsername.isNotBlank()
				val vRows = mutableListOf<@Composable () -> Unit>(
					{
						LinkRow(
							stringResource(R.string.set_chesscom),
							inSettings.chessComUsername.ifEmpty { stringResource(R.string.set_chesscom_none) },
							{ vDialog = SettingsDialog.ChessComUsername },
							stringResource(R.string.set_chesscom_detail),
						)
					},
					{
						ToggleRow(
							stringResource(R.string.set_auto_analysis),
							stringResource(if (vHasUsername) R.string.set_auto_analysis_detail else R.string.set_auto_analysis_need_username),
							inSettings.autoAnalysis && vHasUsername,
							inOnAutoAnalysisChange,
							inEnabled = vHasUsername,
						)
					},
				)
				if (inSettings.autoAnalysis && vHasUsername) {
					vRows.add { LinkRow(stringResource(R.string.set_auto_analysis_time), DailyGoal.formatTime(inSettings.autoAnalysisMinutes), { vDialog = SettingsDialog.AutoAnalysisTime }) }
					vRows.add {
						LinkRow(
							stringResource(R.string.set_auto_battery),
							batteryText(inSettings.autoAnalysisMinBattery),
							{ vDialog = SettingsDialog.AutoAnalysisBattery },
							stringResource(R.string.set_auto_battery_detail),
						)
					}
					if (!inAlarmsAllowed) {
						vRows.add { LinkRow(stringResource(R.string.set_auto_analysis_allow), null, inOnAllowAlarms, stringResource(R.string.set_auto_analysis_allow_detail)) }
					}
				}
				ListGroup(inRows = vRows)
				SegmentedControl(
					listOf(stringResource(R.string.set_speed_fast), stringResource(R.string.set_speed_normal), stringResource(R.string.set_speed_deep)),
					inSettings.analysisSpeed.ordinal,
				) { inIndex -> inOnUpdate { it.copy(analysisSpeed = AnalysisSpeed.entries[inIndex]) } }
				Text(
					stringResource(
						when (inSettings.analysisSpeed) {
							AnalysisSpeed.Fast -> R.string.set_speed_fast_detail
							AnalysisSpeed.Normal -> R.string.set_speed_normal_detail
							AnalysisSpeed.Deep -> R.string.set_speed_deep_detail
						}
					),
					style = ChessPlusTheme.typography.small,
					color = vColors.inkMuted,
				)
			}
			Section(stringResource(R.string.set_section_appearance)) {
				SegmentedControl(
					listOf(stringResource(R.string.set_theme_system), stringResource(R.string.set_theme_light), stringResource(R.string.set_theme_dark)),
					inSettings.themeMode.ordinal,
				) { inIndex -> inOnUpdate { it.copy(themeMode = ThemeMode.entries[inIndex]) } }
			}
			Section(stringResource(R.string.set_section_data)) {
				ListGroup(
					inRows = listOf(
						{ LinkRow(stringResource(R.string.set_export), null, inOnExport, stringResource(R.string.set_export_detail)) },
						{ LinkRow(stringResource(R.string.set_import), null, inOnImport, stringResource(R.string.set_import_row_detail)) },
					),
				)
			}
			Section(stringResource(R.string.set_section_updates)) {
				ListGroup(
					inRows = listOf(
						{
							ToggleRow(
								stringResource(R.string.set_updates_auto), stringResource(R.string.set_updates_auto_detail), inSettings.updatesEnabled,
								{ inOn -> inOnUpdate { it.copy(updatesEnabled = inOn) } },
							)
						},
						{ LinkRow(stringResource(R.string.set_updates_check), null, inOnCheckUpdates) },
					),
				)
			}
			Section(stringResource(R.string.set_section_about)) {
				ListGroup(
					inRows = listOf(
						{
							ListRow {
								RowTexts(stringResource(R.string.set_version), null)
								Text(inVersion, style = ChessPlusTheme.typography.movesSmall, color = vColors.inkMuted)
							}
						},
						{
							ListRow(inOnClick = inOnEngineCheck.takeIf { inEngine != EngineCheckUi.Running }) {
								RowTexts(stringResource(R.string.engine_title), engineCheckText(inEngine))
							}
						},
						{
							ListRow {
								RowTexts(stringResource(R.string.set_credits), stringResource(R.string.set_credits_detail))
							}
						},
					),
				)
			}
		}
		FloatingNavBar(NavTab.Settings, inOnTab)
	}
	when (vDialog) {
		SettingsDialog.Pieces -> PiecesDialog(inSettings.pieceStyle, { inStyle -> inOnUpdate { it.copy(pieceStyle = inStyle) } }) { vDialog = null }
		SettingsDialog.Base -> InfoDialog(stringResource(R.string.set_base_dialog_title), baseDialogText(inBaseInfo), inOnDismiss = { vDialog = null })
		SettingsDialog.Goal ->
			ChoiceDialog(
				stringResource(R.string.set_goal), stringResource(R.string.set_goal_detail), DailyGoal.kGoalOptions, inSettings.dailyGoal,
				{ pluralStringResource(R.plurals.set_goal_option, it, it) }, { inGoal -> inOnUpdate { it.copy(dailyGoal = inGoal) } },
			) { vDialog = null }
		SettingsDialog.AutoAnalysisBattery ->
			ChoiceDialog(
				stringResource(R.string.set_auto_battery), stringResource(R.string.set_auto_battery_detail), AutoAnalysis.kBatteryOptions,
				inSettings.autoAnalysisMinBattery, { batteryText(it) }, { inLevel -> inOnUpdate { it.copy(autoAnalysisMinBattery = inLevel) } },
			) { vDialog = null }
		SettingsDialog.ChessComUsername -> UsernameDialog(inSettings.chessComUsername, { inName -> inOnUpdate { it.copy(chessComUsername = inName.trim()) } }) { vDialog = null }
		SettingsDialog.ReminderTime -> TimeDialog(stringResource(R.string.set_reminder_time), inSettings.reminderMinutes, { inMinutes -> inOnUpdate { it.copy(reminderMinutes = inMinutes) } }) { vDialog = null }
		SettingsDialog.AutoAnalysisTime ->
			TimeDialog(stringResource(R.string.set_auto_analysis_time), inSettings.autoAnalysisMinutes, { inMinutes -> inOnUpdate { it.copy(autoAnalysisMinutes = inMinutes) } }) { vDialog = null }
		null -> Unit
	}
}

/**
 * Aperçu 2 × 2 d'un thème d'échiquier : le choix actif est entouré d'un contour `accent` de 2 dp
 * décalé de 2 dp, les autres d'un filet `line`.
 */
@Composable
private fun BoardPreview(inTheme: BoardTheme, inActive: Boolean, inModifier: Modifier, inOnClick: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	val vDark = kLocalDarkTheme.current
	val vLight = if (vDark) inTheme.lightNight else inTheme.light
	val vDarkSquare = if (vDark) inTheme.darkNight else inTheme.dark
	val vRadius = ChessPlusTheme.radius.radiusSm
	val vShape = RoundedCornerShape(vRadius)
	Column(inModifier.clickable(onClick = inOnClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space1)) {
		Box(
			Modifier
				.fillMaxWidth()
				.aspectRatio(1f)
				.drawBehind {
					if (inActive) {
						val vStroke = 2.dp.toPx()
						val vOutset = 2.dp.toPx() + vStroke / 2
						drawRoundRect(
							vColors.accent,
							Offset(-vOutset, -vOutset),
							Size(size.width + 2 * vOutset, size.height + 2 * vOutset),
							CornerRadius(vRadius.toPx() + vOutset, vRadius.toPx() + vOutset),
							style = Stroke(vStroke),
						)
					}
				}
				.clip(vShape)
				.then(if (inActive) Modifier else Modifier.border(1.dp, vColors.line, vShape)),
		) {
			Column {
				Row(Modifier.weight(1f)) {
					Box(Modifier.weight(1f).fillMaxSize().background(vLight))
					Box(Modifier.weight(1f).fillMaxSize().background(vDarkSquare))
				}
				Row(Modifier.weight(1f)) {
					Box(Modifier.weight(1f).fillMaxSize().background(vDarkSquare))
					Box(Modifier.weight(1f).fillMaxSize().background(vLight))
				}
			}
		}
		Text(
			stringResource(kBoardLabels.getValue(inTheme)),
			style = ChessPlusTheme.typography.small.copy(fontWeight = if (inActive) FontWeight(600) else null),
			color = if (inActive) vColors.ink else vColors.inkMuted,
			maxLines = 1,
		)
	}
}

/**
 * Ligne « Base hors ligne » : nombre de puzzles, taille, état, et bouton compact « Gérer ».
 */
@Composable
private fun BaseRow(inInfo: OfflineBaseInfo?, inOnManage: () -> Unit) {
	ListRow {
		RowTexts(
			stringResource(R.string.set_base),
			if (inInfo == null) stringResource(R.string.set_base_loading) else stringResource(R.string.set_base_detail, formatRating(inInfo.puzzleCount), megabytes(inInfo.sizeBytes)),
		)
		SecondaryButton(
			stringResource(R.string.set_base_manage),
			inOnManage,
			inHeight = kCompactButtonHeight.dp,
			inStyle = ChessPlusTheme.typography.button.copy(fontSize = ChessPlusTheme.typography.small.fontSize),
			inHorizontalPadding = ChessPlusTheme.spacing.space3,
		)
	}
}

/**
 * Formate une taille en mégaoctets (« 48 Mo »).
 */
@Composable
private fun megabytes(inBytes: Long): String = stringResource(R.string.set_base_size, formatRating((inBytes / kBytesPerMegabyte).roundToInt()))

/**
 * Texte de la boîte de dialogue de la base hors ligne.
 */
@Composable
private fun baseDialogText(inInfo: OfflineBaseInfo?): String =
	if (inInfo == null) stringResource(R.string.set_base_loading) else stringResource(R.string.set_base_dialog_detail, formatRating(inInfo.puzzleCount), megabytes(inInfo.sizeBytes))

/**
 * Boîte de dialogue sobre : titre, texte, bouton « Fermer ».
 */
@Composable
private fun InfoDialog(inTitle: String, inText: String, inOnDismiss: () -> Unit, inExtra: (@Composable () -> Unit)? = null) {
	Dialog(onDismissRequest = inOnDismiss) {
		SurfaceCard {
			Text(inTitle, style = ChessPlusTheme.typography.heading, color = ChessPlusTheme.colors.ink)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space2))
			inExtra?.invoke()
			Text(inText, style = ChessPlusTheme.typography.small, color = ChessPlusTheme.colors.inkMuted)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space4))
			SecondaryButton(stringResource(R.string.set_close), inOnDismiss, Modifier.fillMaxWidth())
		}
	}
}

/**
 * Choix dans une liste de valeurs (objectif quotidien, batterie minimale) : titre [inTitle], explication
 * [inDetail], valeurs [inOptions] affichées par [inLabel], le choix actif en `accentSoft`.
 */
@Composable
private fun ChoiceDialog(
	inTitle: String,
	inDetail: String,
	inOptions: List<Int>,
	inSelected: Int,
	inLabel: @Composable (Int) -> String,
	inOnChoose: (Int) -> Unit,
	inOnDismiss: () -> Unit,
) {
	val vColors = ChessPlusTheme.colors
	Dialog(onDismissRequest = inOnDismiss) {
		SurfaceCard {
			Text(inTitle, style = ChessPlusTheme.typography.heading, color = vColors.ink)
			Text(inDetail, style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space3))
			ListGroup(
				inRows = inOptions.map { vOption ->
					{
						val vOn = vOption == inSelected
						ListRow(Modifier.background(if (vOn) vColors.accentSoft else vColors.surfaceRaised), inOnClick = {
							inOnChoose(vOption)
							inOnDismiss()
						}) {
							Text(inLabel(vOption), style = ChessPlusTheme.typography.body, color = if (vOn) vColors.accent else vColors.ink, modifier = Modifier.weight(1f))
							if (vOn) {
								Icon(painterResource(R.drawable.ic_ln_check), contentDescription = null, tint = vColors.accent, modifier = Modifier.size(kIconSize))
							}
						}
					}
				},
			)
		}
	}
}

/**
 * Seuil de batterie affiché : « Aucune » pour 0, sinon le pourcentage (espace fine insécable).
 */
@Composable
private fun batteryText(inLevel: Int): String = if (inLevel == 0) stringResource(R.string.set_auto_battery_none) else "$inLevel$kThinSpace%"

/**
 * Choix d'une heure (rappel, analyse automatique) : titre [inTitle], sélecteur d'heure Material sur 24 heures,
 * puis « Annuler » / « Valider ».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(inTitle: String, inMinutes: Int, inOnChoose: (Int) -> Unit, inOnDismiss: () -> Unit) {
	val vState = rememberTimePickerState(initialHour = inMinutes / 60, initialMinute = inMinutes % 60, is24Hour = true)
	Dialog(onDismissRequest = inOnDismiss) {
		SurfaceCard {
			Text(inTitle, style = ChessPlusTheme.typography.heading, color = ChessPlusTheme.colors.ink)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space4))
			TimePicker(vState, Modifier.align(Alignment.CenterHorizontally))
			Row(horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
				SecondaryButton(stringResource(R.string.set_cancel), inOnDismiss, Modifier.weight(1f))
				PrimaryButton(stringResource(R.string.set_validate), {
					inOnChoose(vState.hour * 60 + vState.minute)
					inOnDismiss()
				}, Modifier.weight(1f))
			}
		}
	}
}

/**
 * Saisie du pseudo Chess.com : champ de saisie, puis « Annuler » / « Valider » (un pseudo vide l'efface).
 */
@Composable
private fun UsernameDialog(inUsername: String, inOnSave: (String) -> Unit, inOnDismiss: () -> Unit) {
	var vName by rememberSaveable { mutableStateOf(inUsername) }
	val vSave = {
		inOnSave(vName)
		inOnDismiss()
	}
	Dialog(onDismissRequest = inOnDismiss) {
		SurfaceCard {
			Text(stringResource(R.string.set_chesscom), style = ChessPlusTheme.typography.heading, color = ChessPlusTheme.colors.ink)
			Text(stringResource(R.string.set_chesscom_dialog), style = ChessPlusTheme.typography.small, color = ChessPlusTheme.colors.inkMuted)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space3))
			InputField(vName, { vName = it }, stringResource(R.string.analysis_username_hint), inImeAction = ImeAction.Done, inOnAction = vSave)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space4))
			Row(horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
				SecondaryButton(stringResource(R.string.set_cancel), inOnDismiss, Modifier.weight(1f))
				PrimaryButton(stringResource(R.string.set_validate), vSave, Modifier.weight(1f))
			}
		}
	}
}

/**
 * Retourne le nom d'un style de pièces.
 */
@Composable
private fun pieceStyleLabel(inStyle: PieceStyle): String = stringResource(
	when (inStyle) {
		PieceStyle.Classic -> R.string.set_pieces_classic
		PieceStyle.Geometric -> R.string.set_pieces_geometric
		PieceStyle.Letters -> R.string.set_pieces_letters
	}
)

/**
 * Choix du style des pièces : chaque style avec un aperçu (roi blanc, dame noire, cavalier blanc,
 * fou noir), le choix actif en `accentSoft` ; crédits en dessous.
 */
@Composable
private fun PiecesDialog(inStyle: PieceStyle, inOnChoose: (PieceStyle) -> Unit, inOnDismiss: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	val vSample = listOf(Piece(Side.White, PieceType.King), Piece(Side.Black, PieceType.Queen), Piece(Side.White, PieceType.Knight), Piece(Side.Black, PieceType.Bishop))
	Dialog(onDismissRequest = inOnDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
		SurfaceCard(Modifier.padding(horizontal = ChessPlusTheme.spacing.space6)) {
			Text(stringResource(R.string.set_pieces), style = ChessPlusTheme.typography.heading, color = vColors.ink)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space3))
			ListGroup(
				inRows = PieceStyle.entries.map { vStyle ->
					{
						val vOn = vStyle == inStyle
						ListRow(Modifier.background(if (vOn) vColors.accentSoft else vColors.surfaceRaised), inOnClick = {
							inOnChoose(vStyle)
							inOnDismiss()
						}) {
							Column(Modifier.weight(1f)) {
								Text(pieceStyleLabel(vStyle), style = ChessPlusTheme.typography.body, color = if (vOn) vColors.accent else vColors.ink)
								Spacer(Modifier.height(ChessPlusTheme.spacing.space1))
								Row(Modifier.clip(RoundedCornerShape(ChessPlusTheme.radius.radiusXs))) {
									vSample.forEachIndexed { inIndex, inPiece ->
										Box(Modifier.size(kPieceSampleSize.dp).background(if (inIndex % 2 == 0) vColors.boardLight else vColors.boardDark)) {
											Image(rememberPiecePainter(inPiece, vStyle), contentDescription = null, modifier = Modifier.fillMaxSize())
										}
									}
								}
							}
							if (vOn) {
								Icon(painterResource(R.drawable.ic_ln_check), contentDescription = null, tint = vColors.accent, modifier = Modifier.size(kIconSize))
							}
						}
					}
				},
			)
			Spacer(Modifier.height(ChessPlusTheme.spacing.space3))
			Text(stringResource(R.string.set_pieces_dialog_detail), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
		}
	}
}

/**
 * Retourne le texte de l'essai du moteur : invitation, analyse en cours, résultat ou erreur.
 */
@Composable
private fun engineCheckText(inEngine: EngineCheckUi): String = when (inEngine) {
	EngineCheckUi.Idle -> stringResource(R.string.engine_idle)
	EngineCheckUi.Running -> stringResource(R.string.engine_running)
	EngineCheckUi.Unavailable -> stringResource(R.string.engine_unavailable)
	EngineCheckUi.Failed -> stringResource(R.string.engine_failed)
	is EngineCheckUi.Done -> stringResource(
		R.string.engine_done,
		inEngine.depth,
		stringResource(R.string.engine_seconds, String.format(Locale.FRANCE, "%.1f", inEngine.durationMs / 1000.0)),
		inEngine.bestMove,
		inEngine.threads,
	)
}
