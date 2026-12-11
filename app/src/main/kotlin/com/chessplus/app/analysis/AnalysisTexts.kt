package com.chessplus.app.analysis

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.chessplus.analysis.chesscom.ChessComException
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.app.R
import java.util.Locale
import kotlin.math.abs

/*
 * Textes et formats de l'analyse des parties, repris de « Notation » d'AnalyzePlus : les nombres sont
 * mis en forme ici (virgule décimale), les mots viennent des ressources Android.
 */

/**
 * Évaluation affichée : en pions (« +0,35 ») ou en coups avant le mat (« #3 », « #-2 ») ; une position
 * de mat affiche le résultat (« 1-0 », « 0-1 »).
 *
 * @param inScore évaluation du point de vue des blancs.
 * @param inDecimals nombre de décimales des évaluations en pions.
 */
fun formatScore(inScore: Score, inDecimals: Int = 2): String = when (inScore) {
	is Score.Centipawns -> (if (inScore.value >= 0) "+" else "-") + String.format(Locale.FRANCE, "%.${inDecimals}f", abs(inScore.value) / 100.0)
	is Score.Mate -> when {
		inScore.moves == 0 -> if (inScore.winning) "1-0" else "0-1"
		inScore.winning -> "#${inScore.moves}"
		else -> "#-${inScore.moves}"
	}
}

/**
 * Évaluation courte de la barre d'évaluation, sans signe : une décimale sous 10 pions, aucune au-delà
 * (« 1,8 », « 12 », « #3 »).
 *
 * @param inScore évaluation du point de vue des blancs.
 */
fun formatBarScore(inScore: Score): String = when (inScore) {
	is Score.Centipawns -> if (abs(inScore.value) >= 1000) "${abs(inScore.value) / 100}" else String.format(Locale.FRANCE, "%.1f", abs(inScore.value) / 100.0)
	is Score.Mate -> if (inScore.moves == 0) (if (inScore.winning) "1-0" else "0-1") else "#${inScore.moves}"
}

/**
 * Précision affichée, une décimale (« 92,4 »).
 */
fun formatAccuracy(inAccuracy: Double): String = String.format(Locale.FRANCE, "%.1f", inAccuracy)

/**
 * Date au format français (« 09/12/2026 »), à partir de celle de Chess.com (« 2026.12.09 ») ; le texte
 * d'origine s'il n'est pas reconnu.
 */
fun formatGameDate(inDate: String): String {
	val vParts = inDate.split('.')
	return if (vParts.size == 3 && vParts.all { vPart -> vPart.all { it.isDigit() } }) "${vParts[2]}/${vParts[1]}/${vParts[0]}" else inDate
}

/**
 * Temps restant d'un joueur dans une position : celui noté après son dernier coup joué, ou la cadence
 * de départ (« 2:58 », « 0:09.4 » sous les 10 secondes, « 1:02:03 » au-delà d'une heure).
 *
 * @param inGame partie.
 * @param inPly position affichée (nombre de demi-coups joués).
 * @param inWhite vrai pour les blancs.
 * @return le temps, ou null s'il n'est pas connu.
 */
fun clockAt(inGame: Game, inPly: Int, inWhite: Boolean): String? {
	val vTenths = inGame.moves.take(inPly).lastOrNull { it.isWhite == inWhite }?.clockTenths
		?: inGame.timeControl?.substringBefore('+')?.takeIf { !it.contains('/') }?.toIntOrNull()?.times(10)
		?: return null
	val vSeconds = vTenths / 10
	return when {
		vSeconds < 10 -> String.format(Locale.ROOT, "0:%02d.%d", vSeconds, vTenths % 10)
		vSeconds >= 3600 -> String.format(Locale.ROOT, "%d:%02d:%02d", vSeconds / 3600, vSeconds % 3600 / 60, vSeconds % 60)
		else -> String.format(Locale.ROOT, "%d:%02d", vSeconds / 60, vSeconds % 60)
	}
}

/**
 * Cadence d'une partie, lue dans le format de Chess.com : secondes et incrément (« 180+2 ») ou
 * partie par correspondance (« 1/86400 » : un coup par jour).
 *
 * @property baseSeconds temps de départ (secondes), 0 pour une partie par correspondance.
 * @property incrementSeconds incrément par coup (secondes).
 * @property daysPerMove jours par coup d'une partie par correspondance, 0 sinon.
 */
data class TimeControl(val baseSeconds: Int, val incrementSeconds: Int, val daysPerMove: Int) {
	companion object {
		/**
		 * Lit une cadence, ou retourne null si elle n'est pas reconnue.
		 */
		fun parse(inText: String): TimeControl? {
			if (inText.contains('/')) {
				val vDays = inText.substringAfter('/').toIntOrNull()?.div(86400) ?: return null
				return TimeControl(0, 0, vDays)
			}
			val vBase = inText.substringBefore('+').toIntOrNull() ?: return null
			return TimeControl(vBase, inText.substringAfter('+', "").toIntOrNull() ?: 0, 0)
		}
	}
}

/**
 * Ancienneté d'une partie, pour la liste des dernières parties.
 */
enum class ElapsedUnit {
	/** Moins d'une minute. */
	Now,

	/** Minutes. */
	Minutes,

	/** Heures. */
	Hours,

	/** Hier (entre 24 et 48 heures). */
	Yesterday,

	/** Jours. */
	Days,
}

/**
 * Retourne l'ancienneté d'une partie : unité et valeur.
 *
 * @param inTimeMs fin de la partie (millisecondes).
 * @param inNowMs heure actuelle (millisecondes).
 */
fun elapsedOf(inTimeMs: Long, inNowMs: Long): Pair<ElapsedUnit, Long> {
	val vMinutes = ((inNowMs - inTimeMs) / 60_000).coerceAtLeast(0)
	return when {
		vMinutes < 1 -> ElapsedUnit.Now to 0L
		vMinutes < 60 -> ElapsedUnit.Minutes to vMinutes
		vMinutes < 24 * 60 -> ElapsedUnit.Hours to vMinutes / 60
		vMinutes < 48 * 60 -> ElapsedUnit.Yesterday to 1L
		else -> ElapsedUnit.Days to vMinutes / (24 * 60)
	}
}

/**
 * Texte de l'ancienneté d'une partie (« il y a 12 min », « hier »).
 */
@Composable
fun elapsedText(inTimeMs: Long, inNowMs: Long): String {
	val (vUnit, vValue) = elapsedOf(inTimeMs, inNowMs)
	return when (vUnit) {
		ElapsedUnit.Now -> stringResource(R.string.analysis_elapsed_now)
		ElapsedUnit.Minutes -> stringResource(R.string.analysis_elapsed_minutes, vValue)
		ElapsedUnit.Hours -> stringResource(R.string.analysis_elapsed_hours, vValue)
		ElapsedUnit.Yesterday -> stringResource(R.string.analysis_elapsed_yesterday)
		ElapsedUnit.Days -> stringResource(R.string.analysis_elapsed_days, vValue)
	}
}

/**
 * Texte d'une cadence (« 3 min + 2 s », « 1 jour par coup ») ; le texte d'origine s'il n'est pas reconnu.
 */
@Composable
fun timeControlText(inText: String): String {
	val vControl = TimeControl.parse(inText) ?: return inText
	if (vControl.daysPerMove > 0) {
		return pluralStringResource(R.plurals.analysis_days_per_move, vControl.daysPerMove, vControl.daysPerMove)
	}
	val vBase = vControl.baseSeconds
	val vBaseText = when {
		vBase >= 60 && vBase % 60 == 0 -> stringResource(R.string.analysis_minutes, vBase / 60)
		vBase >= 60 -> stringResource(R.string.analysis_minutes_seconds, vBase / 60, vBase % 60)
		else -> stringResource(R.string.analysis_seconds, vBase)
	}
	return if (vControl.incrementSeconds > 0) stringResource(R.string.analysis_increment, vBaseText, vControl.incrementSeconds) else vBaseText
}

/**
 * Catégorie de cadence de Chess.com (« bullet », « blitz », « rapid », « daily »).
 */
@Composable
fun timeClassText(inTimeClass: String): String = stringResource(
	when (inTimeClass) {
		"bullet" -> R.string.analysis_class_bullet
		"blitz" -> R.string.analysis_class_blitz
		"rapid" -> R.string.analysis_class_rapid
		"daily" -> R.string.analysis_class_daily
		else -> R.string.analysis_class_classical
	}
)

/**
 * Texte d'une erreur de Chess.com.
 */
@Composable
fun chessComErrorText(inError: ChessComException): String = when (inError) {
	is ChessComException.NotFound -> stringResource(R.string.analysis_error_not_found, inError.id.toString())
	is ChessComException.Network -> stringResource(R.string.analysis_error_network)
	is ChessComException.NotFinished -> stringResource(R.string.analysis_error_not_finished)
	is ChessComException.Variant -> stringResource(R.string.analysis_error_variant, inError.variant)
	is ChessComException.Unreadable -> stringResource(R.string.analysis_error_unreadable)
	is ChessComException.PlayerNotFound -> stringResource(R.string.analysis_error_player, inError.username)
}
