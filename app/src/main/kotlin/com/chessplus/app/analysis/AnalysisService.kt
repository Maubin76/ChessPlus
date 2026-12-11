package com.chessplus.app.analysis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import com.chessplus.app.ChessPlusApplication
import com.chessplus.app.MainActivity
import com.chessplus.app.R
import com.chessplus.app.widget.ChessPlusWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Service au premier plan de la file d'analyse : il garde l'application en vie tant que des parties
 * sont en cours ou en attente, même hors de l'application, avec une notification qui montre
 * l'avancement (règle d'Android pour un travail long), et garde le processeur éveillé écran éteint.
 * Il s'arrête quand la file se vide. Démarré par l'analyse automatique de la nuit, il cherche d'abord
 * les parties des dernières 24 heures.
 */
class AnalysisService : Service() {
	/** Portée du service. */
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

	/** Suivi de la file, lancé au premier démarrage. */
	private var watcher: Job? = null

	/** Vrai pendant la recherche des parties de l'analyse automatique (le service ne s'arrête pas). */
	private val fetching = MutableStateFlow(false)

	/** Verrou qui garde le processeur éveillé écran éteint, pris au démarrage. */
	private var wakeLock: PowerManager.WakeLock? = null

	/**
	 * Pas de liaison : le service est démarré, jamais lié.
	 */
	override fun onBind(inIntent: Intent?): IBinder? = null

	/**
	 * Démarre (ou arrête la file, action « Arrêter » de la notification ; ou cherche les parties de la
	 * nuit, analyse automatique) et suit la file pour mettre la notification à jour, jusqu'à ce qu'elle se vide.
	 */
	override fun onStartCommand(inIntent: Intent?, inFlags: Int, inStartId: Int): Int {
		val vContainer = (application as ChessPlusApplication).container
		val vQueue = vContainer.analysisQueue
		if (inIntent?.action == kActionStop) {
			vQueue.stop()
		}
		startForeground(kProgressId, progressNotification(this, vQueue.state.value, inIntent?.action == kActionAuto), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
		if (wakeLock == null) {
			wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, kWakeLockTag).apply { acquire(kWakeLockTimeoutMs) }
		}
		if (inIntent?.action == kActionAuto && !fetching.value) {
			// Levé avant le suivi : le service ne doit pas s'arrêter avant que la file reçoive les parties.
			fetching.value = true
			scope.launch {
				try {
					AutoAnalysis.enqueueRecent(vContainer)
				} finally {
					fetching.value = false
				}
			}
		}
		if (watcher == null) {
			watcher = scope.launch {
				// Notification mise à jour seulement quand ce qu'elle montre change (Android ignore les mises à jour trop fréquentes).
				var vShown: List<Any?>? = null
				combine(vQueue.state, fetching) { vState, vFetching -> vState to vFetching }.collect { (vState, vFetching) ->
					if (!vState.active && !vFetching) {
						stopForeground(STOP_FOREGROUND_REMOVE)
						stopSelf()
						return@collect
					}
					val vKey = listOf(vState.current?.game?.id, vState.batchDone, vState.batchTotal, (vState.fraction * kProgressMax).toInt(), vFetching)
					if (vKey != vShown && canNotify(this@AnalysisService)) {
						vShown = vKey
						getSystemService(NotificationManager::class.java).notify(kProgressId, progressNotification(this@AnalysisService, vState, vFetching))
					}
				}
			}
		}
		return START_NOT_STICKY
	}

	/**
	 * Arrête le suivi de la file et rend le processeur.
	 */
	override fun onDestroy() {
		scope.cancel()
		wakeLock?.takeIf { it.isHeld }?.release()
		wakeLock = null
		super.onDestroy()
	}

	companion object {
		/** Canal de la notification d'avancement (discrète). */
		private const val kProgressChannel = "analysis_progress"

		/** Canal de la notification de fin. */
		private const val kDoneChannel = "analysis_done"

		/** Canal de la notification de fin de l'analyse automatique (discrète : ni son ni vibration). */
		private const val kAutoDoneChannel = "analysis_auto_done"

		/** Identifiant de la notification d'avancement. */
		private const val kProgressId = 2

		/** Identifiant de la notification de fin. */
		private const val kDoneId = 3

		/** Action de la notification : arrêter la file. */
		private const val kActionStop = "com.chessplus.app.STOP_ANALYSIS"

		/** Action de l'alarme de la nuit : chercher et analyser les parties des dernières 24 heures. */
		private const val kActionAuto = "com.chessplus.app.AUTO_ANALYSIS"

		/** Nom du verrou de réveil (visible dans les statistiques de batterie). */
		private const val kWakeLockTag = "ChessPlus:analyse"

		/** Durée maximale du verrou de réveil, par sécurité (3 heures). */
		private const val kWakeLockTimeoutMs = 3L * 60 * 60 * 1000

		/** Valeur de [ChessPlusWidget.kExtraOpen] : onglet Analyse. */
		const val kOpenAnalysis = "analysis"

		/**
		 * Crée les canaux de notification de l'analyse (sans effet s'ils existent déjà).
		 */
		fun createChannels(inContext: Context) {
			val vManager = inContext.getSystemService(NotificationManager::class.java)
			vManager.createNotificationChannel(
				NotificationChannel(kProgressChannel, inContext.getString(R.string.queue_channel_progress), NotificationManager.IMPORTANCE_LOW).apply {
					description = inContext.getString(R.string.queue_channel_progress_detail)
				}
			)
			vManager.createNotificationChannel(
				NotificationChannel(kDoneChannel, inContext.getString(R.string.queue_channel_done), NotificationManager.IMPORTANCE_DEFAULT).apply {
					description = inContext.getString(R.string.queue_channel_done_detail)
				}
			)
			vManager.createNotificationChannel(
				NotificationChannel(kAutoDoneChannel, inContext.getString(R.string.queue_channel_auto_done), NotificationManager.IMPORTANCE_LOW).apply {
					description = inContext.getString(R.string.queue_channel_auto_done_detail)
				}
			)
		}

		/**
		 * Démarre le service (appelé quand la file reçoit du travail, depuis l'application au premier plan).
		 */
		fun start(inContext: Context) {
			inContext.startForegroundService(Intent(inContext, AnalysisService::class.java))
		}

		/**
		 * Démarre le service pour l'analyse automatique de la nuit (depuis l'alarme exacte).
		 */
		fun startAuto(inContext: Context) {
			inContext.startForegroundService(Intent(inContext, AnalysisService::class.java).setAction(kActionAuto))
		}

		/**
		 * Envoie la notification « Analyses terminées » ([inCount] parties), qui ouvre l'onglet Analyse ;
		 * sans son ni vibration pour l'analyse automatique de la nuit ([inQuiet]).
		 */
		fun notifyDone(inContext: Context, inCount: Int, inQuiet: Boolean = false) {
			if (!canNotify(inContext)) return
			val vNotification = Notification.Builder(inContext, if (inQuiet) kAutoDoneChannel else kDoneChannel)
				.setSmallIcon(R.drawable.ic_stat_analysis)
				.setContentTitle(inContext.getString(if (inQuiet) R.string.queue_auto_done_title else R.string.queue_done_title))
				.setContentText(inContext.resources.getQuantityString(R.plurals.queue_done_text, inCount, inCount))
				.setContentIntent(openIntent(inContext))
				.setAutoCancel(true)
				.build()
			inContext.getSystemService(NotificationManager::class.java).notify(kDoneId, vNotification)
		}

		/**
		 * Indique si l'application peut envoyer des notifications.
		 */
		private fun canNotify(inContext: Context): Boolean =
			inContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

		/**
		 * Retourne l'intention qui ouvre l'onglet Analyse.
		 */
		private fun openIntent(inContext: Context): PendingIntent {
			val vIntent = Intent(inContext, MainActivity::class.java)
				.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
				.putExtra(ChessPlusWidget.kExtraOpen, kOpenAnalysis)
			return PendingIntent.getActivity(inContext, kDoneId, vIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
		}

		/**
		 * Construit la notification d'avancement : partie en cours, rang dans la série, barre de progression,
		 * « Arrêter » ; pendant la recherche des parties de la nuit ([inFetching]), un message d'attente.
		 */
		private fun progressNotification(inContext: Context, inState: AnalysisQueueState, inFetching: Boolean = false): Notification {
			val vGame = inState.current?.game
			val vRank = (inState.batchDone + 1).coerceAtMost(inState.batchTotal.coerceAtLeast(1))
			val vText = vGame?.let { inContext.getString(R.string.queue_progress_text, vRank, inState.batchTotal.coerceAtLeast(1), it.white.name, it.black.name) }
				?: inContext.getString(if (inFetching && !inState.active) R.string.queue_auto_fetching else R.string.queue_progress_waiting)
			val vStop = PendingIntent.getService(
				inContext, kProgressId, Intent(inContext, AnalysisService::class.java).setAction(kActionStop), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
			)
			return Notification.Builder(inContext, kProgressChannel)
				.setSmallIcon(R.drawable.ic_stat_analysis)
				.setContentTitle(inContext.getString(R.string.queue_progress_title))
				.setContentText(vText)
				.setProgress(kProgressMax, (inState.fraction * kProgressMax).toInt(), false)
				.setOngoing(true)
				.setOnlyAlertOnce(true)
				.setContentIntent(openIntent(inContext))
				.addAction(Notification.Action.Builder(null, inContext.getString(R.string.queue_stop), vStop).build())
				.build()
		}

		/** Graduation de la barre de progression. */
		private const val kProgressMax = 100
	}
}
