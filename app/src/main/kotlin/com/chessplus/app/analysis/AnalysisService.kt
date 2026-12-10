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
import com.chessplus.app.ChessPlusApplication
import com.chessplus.app.MainActivity
import com.chessplus.app.R
import com.chessplus.app.widget.ChessPlusWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Service au premier plan de la file d'analyse : il garde l'application en vie tant que des parties
 * sont en cours ou en attente, même hors de l'application, avec une notification qui montre
 * l'avancement (règle d'Android pour un travail long). Il s'arrête quand la file se vide.
 */
class AnalysisService : Service() {
	/** Portée du service. */
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

	/** Suivi de la file, lancé au premier démarrage. */
	private var watcher: Job? = null

	/**
	 * Pas de liaison : le service est démarré, jamais lié.
	 */
	override fun onBind(inIntent: Intent?): IBinder? = null

	/**
	 * Démarre (ou arrête la file, action « Arrêter » de la notification) et suit la file pour mettre la
	 * notification à jour, jusqu'à ce qu'elle se vide.
	 */
	override fun onStartCommand(inIntent: Intent?, inFlags: Int, inStartId: Int): Int {
		val vQueue = (application as ChessPlusApplication).container.analysisQueue
		if (inIntent?.action == kActionStop) {
			vQueue.stop()
		}
		startForeground(kProgressId, progressNotification(this, vQueue.state.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
		if (watcher == null) {
			watcher = scope.launch {
				// Notification mise à jour seulement quand ce qu'elle montre change (Android ignore les mises à jour trop fréquentes).
				var vShown: List<Any?>? = null
				vQueue.state.collect { vState ->
					if (!vState.active) {
						stopForeground(STOP_FOREGROUND_REMOVE)
						stopSelf()
						return@collect
					}
					val vKey = listOf(vState.current?.game?.id, vState.batchDone, vState.batchTotal, (vState.fraction * kProgressMax).toInt())
					if (vKey != vShown && canNotify(this@AnalysisService)) {
						vShown = vKey
						getSystemService(NotificationManager::class.java).notify(kProgressId, progressNotification(this@AnalysisService, vState))
					}
				}
			}
		}
		return START_NOT_STICKY
	}

	/**
	 * Arrête le suivi de la file.
	 */
	override fun onDestroy() {
		scope.cancel()
		super.onDestroy()
	}

	companion object {
		/** Canal de la notification d'avancement (discrète). */
		private const val kProgressChannel = "analysis_progress"

		/** Canal de la notification de fin. */
		private const val kDoneChannel = "analysis_done"

		/** Identifiant de la notification d'avancement. */
		private const val kProgressId = 2

		/** Identifiant de la notification de fin. */
		private const val kDoneId = 3

		/** Action de la notification : arrêter la file. */
		private const val kActionStop = "com.chessplus.app.STOP_ANALYSIS"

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
		}

		/**
		 * Démarre le service (appelé quand la file reçoit du travail, depuis l'application au premier plan).
		 */
		fun start(inContext: Context) {
			inContext.startForegroundService(Intent(inContext, AnalysisService::class.java))
		}

		/**
		 * Envoie la notification « Analyses terminées » ([inCount] parties), qui ouvre l'onglet Analyse.
		 */
		fun notifyDone(inContext: Context, inCount: Int) {
			if (!canNotify(inContext)) return
			val vNotification = Notification.Builder(inContext, kDoneChannel)
				.setSmallIcon(R.drawable.ic_stat_analysis)
				.setContentTitle(inContext.getString(R.string.queue_done_title))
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
		 * Construit la notification d'avancement : partie en cours, rang dans la série, barre de progression, « Arrêter ».
		 */
		private fun progressNotification(inContext: Context, inState: AnalysisQueueState): Notification {
			val vGame = inState.current?.game
			val vRank = (inState.batchDone + 1).coerceAtMost(inState.batchTotal.coerceAtLeast(1))
			val vText = vGame?.let { inContext.getString(R.string.queue_progress_text, vRank, inState.batchTotal.coerceAtLeast(1), it.white.name, it.black.name) }
				?: inContext.getString(R.string.queue_progress_waiting)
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
