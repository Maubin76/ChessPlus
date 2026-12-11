package com.chessplus.app.analysis

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import com.chessplus.analysis.chesscom.ArchiveGame
import com.chessplus.analysis.chesscom.ChessComException
import com.chessplus.app.AppContainer
import com.chessplus.app.ChessPlusApplication
import com.chessplus.app.goal.DailyGoal
import com.chessplus.app.settings.Settings
import kotlinx.coroutines.flow.first

/**
 * Analyse automatique de la nuit : une alarme exacte (autorisation « Alarmes et rappels ») réveille
 * chaque jour à l'heure choisie le service d'analyse, qui télécharge les parties Chess.com des
 * dernières 24 heures et les confie à la file, sans bruit. Une alarme exacte est nécessaire : c'est
 * l'une des rares occasions où Android laisse démarrer un service au premier plan depuis l'arrière-plan.
 * Sous le seuil de batterie des réglages, la nuit est sautée, sauf si le téléphone est en charge.
 */
object AutoAnalysis {
	/** Heure par défaut : 3 h du matin, en minutes depuis minuit. */
	const val kDefaultMinutes = 3 * 60

	/** Profondeur de la recherche : parties terminées dans les dernières 24 heures. */
	const val kWindowMs = 24L * 60 * 60 * 1000

	/** Seuils de batterie proposés, en pourcentage (0 : aucun seuil). */
	val kBatteryOptions = listOf(0, 20, 30, 50, 70)

	/** Seuil de batterie par défaut, en pourcentage. */
	const val kDefaultMinBattery = 30

	/** Code de la demande d'alarme (celle du rappel de l'objectif utilise 1). */
	private const val kRequestCode = 2

	/** Millisecondes dans une seconde (heures de fin des parties Chess.com). */
	private const val kMsPerSecond = 1000L

	/**
	 * Indique si l'application peut programmer des alarmes exactes (autorisation « Alarmes et rappels »).
	 */
	fun canSchedule(inContext: Context): Boolean = inContext.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

	/**
	 * Indique si l'analyse automatique doit tourner selon les réglages (activée, pseudo connu).
	 */
	fun isEnabled(inSettings: Settings): Boolean = inSettings.autoAnalysis && inSettings.chessComUsername.isNotBlank()

	/**
	 * Indique si la batterie permet l'analyse : téléphone en charge, ou niveau [inLevel] (pourcentage,
	 * négatif s'il est inconnu) au moins égal au seuil [inThreshold].
	 */
	fun batteryAllows(inLevel: Int, inCharging: Boolean, inThreshold: Int): Boolean = inCharging || inLevel < 0 || inLevel >= inThreshold

	/**
	 * Indique si la batterie du téléphone permet l'analyse selon le seuil des réglages.
	 */
	fun batteryAllowsNow(inContext: Context, inSettings: Settings): Boolean {
		val vBattery = inContext.getSystemService(BatteryManager::class.java)
		val vLevel = vBattery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
		return batteryAllows(if (vLevel == Int.MIN_VALUE) -1 else vLevel, vBattery.isCharging, inSettings.autoAnalysisMinBattery)
	}

	/**
	 * Programme la prochaine analyse selon les réglages, ou l'annule si elle est désactivée ou si
	 * l'autorisation des alarmes exactes manque.
	 */
	fun schedule(inContext: Context, inSettings: Settings, inNow: Long = System.currentTimeMillis()) {
		val vAlarms = inContext.getSystemService(AlarmManager::class.java)
		val vIntent = alarmIntent(inContext)
		vAlarms.cancel(vIntent)
		if (isEnabled(inSettings) && vAlarms.canScheduleExactAlarms()) {
			vAlarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, DailyGoal.nextReminder(inNow, inSettings.autoAnalysisMinutes), vIntent)
		}
	}

	/**
	 * Choisit les parties à analyser : terminées dans les dernières 24 heures, ni déjà analysées ni déjà
	 * dans la file, les plus anciennes d'abord.
	 */
	fun selectGames(inGames: List<ArchiveGame>, inAnalyzed: Set<Long>, inQueued: (Long) -> Boolean, inNow: Long): List<ArchiveGame> =
		inGames
			.filter { it.endTime * kMsPerSecond >= inNow - kWindowMs && it.id !in inAnalyzed && !inQueued(it.id) }
			.sortedBy { it.endTime }

	/**
	 * Télécharge les dernières parties du joueur des réglages et confie à la file, sans bruit, celles
	 * des dernières 24 heures qui restent à analyser. Retourne le nombre de parties ajoutées (0 si
	 * Chess.com ne répond pas : la nuit est simplement sautée).
	 */
	suspend fun enqueueRecent(inContainer: AppContainer, inNow: Long = System.currentTimeMillis()): Int {
		val vUsername = inContainer.settingsStore.settings.value.chessComUsername.trim()
		if (vUsername.isEmpty()) return 0
		val vGames = try {
			inContainer.chessComClient.fetchRecentGames(vUsername)
		} catch (_: ChessComException) {
			return 0
		}
		val vAnalyzed = inContainer.analysisRepository().observeSummaries().first().map { it.id }.toSet()
		val vQueue = inContainer.analysisQueue
		var vCount = 0
		for (vGame in selectGames(vGames, vAnalyzed, vQueue.state.value::contains, inNow)) {
			val vReplayed = try {
				vGame.toGame()
			} catch (_: IllegalArgumentException) {
				continue
			}
			vQueue.enqueue(vReplayed, inQuiet = true)
			vCount++
		}
		return vCount
	}

	/**
	 * Retourne l'intention de l'alarme, adressée à [AutoAnalysisReceiver].
	 */
	private fun alarmIntent(inContext: Context): PendingIntent =
		PendingIntent.getBroadcast(inContext, kRequestCode, Intent(inContext, AutoAnalysisReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/**
 * Déclenchement de l'analyse automatique : démarre le service d'analyse (permis depuis une alarme
 * exacte) si la batterie le permet, puis programme l'alarme du lendemain.
 */
class AutoAnalysisReceiver : BroadcastReceiver() {
	/**
	 * Démarre le service si l'analyse automatique est toujours activée et si la batterie le permet.
	 */
	override fun onReceive(inContext: Context, inIntent: Intent) {
		val vSettings = (inContext.applicationContext as ChessPlusApplication).container.settingsStore.settings.value
		if (AutoAnalysis.isEnabled(vSettings) && AutoAnalysis.batteryAllowsNow(inContext, vSettings)) {
			// Refus possible malgré l'alarme exacte (restrictions du constructeur) : la nuit est alors sautée.
			runCatching { AnalysisService.startAuto(inContext) }
		}
		AutoAnalysis.schedule(inContext, vSettings)
	}
}

/**
 * Reprogramme l'analyse automatique après un redémarrage, une mise à jour de l'application, un
 * changement d'heure ou l'octroi de l'autorisation « Alarmes et rappels ».
 */
class AutoAnalysisRescheduler : BroadcastReceiver() {
	/**
	 * Reprogramme l'alarme selon les réglages courants.
	 */
	override fun onReceive(inContext: Context, inIntent: Intent) {
		AutoAnalysis.schedule(inContext, (inContext.applicationContext as ChessPlusApplication).container.settingsStore.settings.value)
	}
}
