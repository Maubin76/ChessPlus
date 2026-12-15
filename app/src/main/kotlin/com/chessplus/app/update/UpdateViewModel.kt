package com.chessplus.app.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.chessplus.app.AppContainer
import com.chessplus.app.R
import com.chessplus.app.settings.SettingsStore
import com.chessplus.app.ui.components.GhostButton
import com.chessplus.app.ui.components.PrimaryButton
import com.chessplus.app.ui.components.ProgressBar
import com.chessplus.app.ui.components.SecondaryButton
import com.chessplus.app.ui.components.SurfaceCard
import com.chessplus.app.ui.components.formatRating
import com.chessplus.app.ui.components.kThinSpace
import com.chessplus.app.ui.theme.ChessPlusTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * État de la fenêtre de mise à jour.
 *
 * @property offer mise à jour proposée.
 * @property progress avancement du téléchargement, de 0 à 1, ou null avant le téléchargement.
 * @property error raison de l'échec du téléchargement ou de l'installation, ou null sans échec.
 * @property needPermission vrai si l'APK attend l'autorisation « Installer des applis inconnues ».
 */
data class UpdateUiState(
	val offer: UpdateOffer,
	val progress: Float? = null,
	val error: String? = null,
	val needPermission: Boolean = false,
) {
	/** Vrai pendant le téléchargement ou l'installation. */
	val loading: Boolean
		get() = progress != null && error == null
}

/**
 * Mises à jour, même système que PatrimoinePlus : vérification au lancement (version release seulement,
 * l'APK publié n'ayant pas la signature d'une version de développement), fenêtre, téléchargement vérifié
 * dans le cache, puis installation par l'installeur du système ; « Vérifier maintenant » dans les réglages.
 *
 * @property settings réglages (vérification au lancement, version ignorée).
 * @property source source de la dernière release.
 * @property installer installeur de l'APK.
 * @property cacheDir dossier des APK téléchargés, vidé au lancement.
 * @property version version installée.
 */
class UpdateViewModel(
	private val settings: SettingsStore,
	private val source: ReleaseSource,
	private val installer: ApkInstaller,
	private val cacheDir: File,
	val version: String,
	inAutoCheck: Boolean,
) : ViewModel() {
	/** État publié. */
	private val mutableState = MutableStateFlow<UpdateUiState?>(null)

	/** Fenêtre de mise à jour, ou null sans. */
	val state: StateFlow<UpdateUiState?> = mutableState.asStateFlow()

	/** Téléchargement en cours. */
	private var download: Job? = null

	/** APK prêt, en attente de l'autorisation d'installer. */
	private var apk: File? = null

	init {
		viewModelScope.launch {
			// APK d'une mise à jour déjà installée (ou abandonnée) : plus utile.
			withContext(Dispatchers.IO) { cacheDir.deleteRecursively() }
			val vSettings = settings.settings.value
			if (inAutoCheck && vSettings.updatesEnabled) {
				(checkUpdate(source, version, vSettings.ignoredUpdate) as? UpdateCheck.Available)?.let { mutableState.value = UpdateUiState(it.offer) }
			}
		}
		viewModelScope.launch {
			installer.events.collect { vEvent ->
				if (vEvent is InstallEvent.Failed) mutableState.update { it?.copy(progress = null, error = vEvent.message) }
			}
		}
	}

	/**
	 * Vérification demandée depuis les réglages : fenêtre (même pour une version ignorée) si une version
	 * plus récente existe ; sinon [inOnResult] reçoit le résultat (à jour, ou GitHub injoignable).
	 */
	fun checkNow(inOnResult: (UpdateCheck) -> Unit) {
		viewModelScope.launch {
			when (val vCheck = checkUpdate(source, version)) {
				is UpdateCheck.Available -> mutableState.value = UpdateUiState(vCheck.offer)
				else -> inOnResult(vCheck)
			}
		}
	}

	/**
	 * « Mettre à jour » : télécharge l'APK et vérifie son empreinte, puis l'installe ; sans autorisation
	 * d'installer, ouvre l'écran d'Android pour la donner (l'installation reprend au retour dans l'application).
	 */
	fun update() {
		val vState = mutableState.value ?: return
		if (download?.isActive == true) return
		apk?.takeIf { it.exists() }?.let { return installOrAsk(it) }
		mutableState.value = vState.copy(progress = 0f, error = null)
		download = viewModelScope.launch {
			try {
				val vApk = downloadAsset(vState.offer.asset, File(cacheDir, vState.offer.asset.name)) { vProgress ->
					mutableState.update { it?.copy(progress = vProgress) }
				}
				apk = vApk
				installOrAsk(vApk)
			} catch (vCancel: CancellationException) {
				mutableState.update { it?.copy(progress = null) }
				throw vCancel
			} catch (vError: Exception) {
				mutableState.update { it?.copy(progress = null, error = vError.message.orEmpty()) }
			}
		}
	}

	/**
	 * Installe l'APK si l'autorisation est donnée ; sinon l'explique et ouvre l'écran d'Android.
	 */
	private fun installOrAsk(inApk: File) {
		if (!installer.canInstall()) {
			mutableState.update { it?.copy(progress = null, needPermission = true) }
			installer.openPermission()
			return
		}
		mutableState.update { it?.copy(progress = 1f, needPermission = false) }
		viewModelScope.launch {
			try {
				installer.install(inApk)
			} catch (vError: Exception) {
				mutableState.update { it?.copy(progress = null, error = vError.message.orEmpty()) }
			}
		}
	}

	/**
	 * Retour dans l'application : si l'APK attendait l'autorisation et qu'elle est maintenant donnée,
	 * l'installation reprend.
	 */
	fun onResume() {
		val vApk = apk ?: return
		if (mutableState.value?.needPermission == true && installer.canInstall()) installOrAsk(vApk)
	}

	/**
	 * Interrompt le téléchargement ; la fenêtre reste ouverte.
	 */
	fun cancel() {
		download?.cancel()
		download = null
		mutableState.update { it?.copy(progress = null) }
	}

	/**
	 * Ferme la fenêtre ; la question reviendra au prochain lancement.
	 */
	fun later() {
		cancel()
		mutableState.value = null
	}

	/**
	 * Ne plus proposer la version de la fenêtre (les versions suivantes le seront).
	 */
	fun ignore() {
		val vVersion = mutableState.value?.offer?.version ?: return
		later()
		settings.update { it.copy(ignoredUpdate = vVersion) }
	}

	companion object {
		/**
		 * Retourne la fabrique du ViewModel.
		 */
		fun factory(inContainer: AppContainer, inVersion: String): ViewModelProvider.Factory = viewModelFactory {
			initializer {
				UpdateViewModel(inContainer.settingsStore, inContainer.releaseSource, inContainer.apkInstaller, inContainer.updateCacheDir, inVersion, inContainer.autoUpdateCheck)
			}
		}
	}
}

/**
 * Fenêtre de mise à jour, affichée quand une nouvelle version est proposée ; reprend l'installation au
 * retour de l'écran d'autorisation.
 */
@Composable
fun UpdatePrompt(inViewModel: UpdateViewModel) {
	val vState by inViewModel.state.collectAsStateWithLifecycle()
	LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { inViewModel.onResume() }
	vState?.let { UpdateDialog(it, inViewModel::update, inViewModel::later, inViewModel::ignore, inViewModel::cancel) }
}

/**
 * Fenêtre « nouvelle version disponible » : version proposée et installée, taille de l'APK, puis
 * « Mettre à jour », « Ignorer cette version » et « Plus tard ». Pendant le téléchargement : barre
 * d'avancement et « Annuler ».
 *
 * @param inState état.
 * @param inOnUpdate télécharge et installe (ou réessaie après un échec).
 * @param inOnLater ferme ; la question reviendra au prochain lancement.
 * @param inOnIgnore ne plus proposer cette version.
 * @param inOnCancel interrompt le téléchargement.
 */
@Composable
fun UpdateDialog(inState: UpdateUiState, inOnUpdate: () -> Unit, inOnLater: () -> Unit, inOnIgnore: () -> Unit, inOnCancel: () -> Unit) {
	val vColors = ChessPlusTheme.colors
	val vOffer = inState.offer
	Dialog(onDismissRequest = { if (!inState.loading) inOnLater() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
		SurfaceCard(Modifier.padding(horizontal = ChessPlusTheme.spacing.space6)) {
			Column(verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space3)) {
				Text(stringResource(R.string.update_title, vOffer.version), style = ChessPlusTheme.typography.heading, color = vColors.ink)
				Text(stringResource(R.string.update_detail, vOffer.current, megabytes(vOffer.asset.size)), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
				if (inState.needPermission) {
					Text(stringResource(R.string.update_need_permission), style = ChessPlusTheme.typography.small, color = vColors.inkMuted)
				}
				val vProgress = inState.progress
				if (inState.loading && vProgress != null) {
					val vPercent = (vProgress * 100).roundToInt()
					ProgressBar(vProgress)
					Text(
						if (vPercent >= 100) stringResource(R.string.update_installing) else stringResource(R.string.update_downloading, "$vPercent$kThinSpace%"),
						style = ChessPlusTheme.typography.small,
						color = vColors.inkMuted,
					)
				}
				inState.error?.let {
					Text(stringResource(R.string.update_failed, it.ifEmpty { stringResource(R.string.update_unknown_error) }), style = ChessPlusTheme.typography.small, color = vColors.danger)
				}
				if (inState.loading) {
					SecondaryButton(stringResource(R.string.update_cancel), inOnCancel, Modifier.fillMaxWidth())
				} else {
					val vAction = when {
						inState.error != null -> R.string.update_retry
						inState.needPermission -> R.string.update_install
						else -> R.string.update_action
					}
					// Boutons empilés : « Ignorer cette version » ne tient pas sur une demi-largeur.
					Column {
						PrimaryButton(stringResource(vAction), inOnUpdate, Modifier.fillMaxWidth())
						GhostButton(stringResource(R.string.update_later), inOnLater, Modifier.fillMaxWidth())
						GhostButton(stringResource(R.string.update_ignore), inOnIgnore, Modifier.fillMaxWidth())
					}
				}
			}
		}
	}
}

/**
 * Taille en mégaoctets arrondie (« 107 Mo »).
 */
@Composable
private fun megabytes(inBytes: Long): String = stringResource(R.string.update_size, formatRating((inBytes / kBytesPerMegabyte).roundToInt().coerceAtLeast(1)))

/** Octets dans un mégaoctet. */
private const val kBytesPerMegabyte = 1_000_000.0
