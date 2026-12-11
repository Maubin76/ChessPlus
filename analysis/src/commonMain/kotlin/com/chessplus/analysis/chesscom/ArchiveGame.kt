package com.chessplus.analysis.chesscom

import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.chesscom.Tcn
import com.chessplus.core.rules.kStandardFen
import kotlinx.serialization.json.JsonObject

/**
 * Partie terminée d'un joueur, lue dans les archives mensuelles de l'API publique de Chess.com
 * (`api.chess.com/pub/player/{pseudo}/games/{année}/{mois}`). Les coups ne sont rejoués qu'à
 * l'ouverture de la partie ([toGame]).
 *
 * @property id identifiant de la partie.
 * @property url lien de la partie.
 * @property white joueur des blancs.
 * @property black joueur des noirs.
 * @property result résultat (« 1-0 », « 0-1 », « 1/2-1/2 »).
 * @property endTime fin de la partie (secondes depuis 1970).
 * @property timeControl cadence (« 180+2 », « 1/86400 »).
 * @property timeClass catégorie de Chess.com (« bullet », « blitz », « rapid », « daily »).
 * @property tcn coups au format TCN.
 * @property initialFen position de départ.
 * @property pgn partie au format PGN (en-têtes et temps restant après chaque coup).
 */
data class ArchiveGame(
	val id: Long,
	val url: String,
	val white: Player,
	val black: Player,
	val result: String,
	val endTime: Long,
	val timeControl: String,
	val timeClass: String,
	val tcn: String,
	val initialFen: String,
	val pgn: String,
) {
	companion object {
		/** En-tête PGN (« [ECO "B22"] »). */
		private val kHeader = Regex("""^\[(\w+) "(.*)"]\s*$""", RegexOption.MULTILINE)

		/** Temps restant après un coup, dans un commentaire PGN (« {[%clk 0:02:59.9]} »). */
		private val kClock = Regex("""\[%clk (\d+):(\d{2}):(\d{2})(?:\.(\d))?]""")

		/** Résultats de nulle d'un joueur dans l'API. */
		private val kDrawResults = setOf("agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient")

		/**
		 * Lit une partie d'une archive mensuelle.
		 *
		 * @param inObject partie de l'archive.
		 * @return la partie, ou null si ce n'est pas une partie d'échecs classiques analysable.
		 */
		fun fromJson(inObject: JsonObject): ArchiveGame? {
			if (inObject.text("rules", "chess") != "chess") return null
			val vUrl = inObject.text("url")
			val vId = vUrl.substringAfterLast('/').toLongOrNull() ?: return null
			val vTcn = inObject.text("tcn").ifEmpty { return null }
			val vWhite = inObject.requireChild("white")
			val vBlack = inObject.requireChild("black")
			val vWhiteResult = vWhite.text("result")
			val vBlackResult = vBlack.text("result")
			val vResult = when {
				vWhiteResult == "win" -> "1-0"
				vBlackResult == "win" -> "0-1"
				vWhiteResult in kDrawResults || vBlackResult in kDrawResults -> "1/2-1/2"
				else -> "*"
			}
			return ArchiveGame(
				id = vId,
				url = vUrl,
				white = Player(vWhite.text("username", "?"), vWhite.integer("rating").takeIf { it > 0 }, null),
				black = Player(vBlack.text("username", "?"), vBlack.integer("rating").takeIf { it > 0 }, null),
				result = vResult,
				endTime = inObject.long("end_time"),
				timeControl = inObject.text("time_control"),
				timeClass = inObject.text("time_class"),
				tcn = vTcn,
				initialFen = inObject.text("initial_setup").ifEmpty { kStandardFen },
				pgn = inObject.text("pgn"),
			)
		}

		/**
		 * Temps restant après chaque coup, lu dans les commentaires du PGN.
		 *
		 * @param inPgn partie au format PGN.
		 * @return le temps restant (dixièmes de seconde) après chaque coup, dans l'ordre.
		 */
		fun clocks(inPgn: String): List<Int> = kClock.findAll(inPgn).map { vMatch ->
			val (vHours, vMinutes, vSeconds) = vMatch.destructured
			val vTenths = vMatch.groupValues[4].ifEmpty { "0" }.toInt()
			((vHours.toInt() * 60 + vMinutes.toInt()) * 60 + vSeconds.toInt()) * 10 + vTenths
		}.toList()

		/**
		 * En-têtes du PGN.
		 *
		 * @param inPgn partie au format PGN.
		 * @return les en-têtes, par nom.
		 */
		fun headers(inPgn: String): Map<String, String> = kHeader.findAll(inPgn).associate { it.groupValues[1] to it.groupValues[2] }
	}

	/**
	 * Indique si un joueur (pseudo, sans tenir compte de la casse) a les noirs.
	 *
	 * @param inUsername pseudo.
	 * @return vrai s'il a les noirs.
	 */
	fun isBlack(inUsername: String): Boolean = black.name.equals(inUsername.trim(), ignoreCase = true)

	/**
	 * Construit la partie complète : coups rejoués et vérifiés, temps restant, en-têtes.
	 *
	 * @return la partie.
	 * @throws IllegalArgumentException si les coups ne sont pas valides.
	 */
	fun toGame(): Game {
		val vHeaders = headers(pgn)
		val vMoves = Tcn.decode(tcn).map { it.toUci() }
		val vClocks = clocks(pgn).takeIf { it.size == vMoves.size } ?: emptyList()
		return Game(
			id = id,
			url = url,
			white = white,
			black = black,
			result = result,
			termination = vHeaders["Termination"],
			date = vHeaders["Date"],
			timeControl = timeControl.ifEmpty { null },
			eco = vHeaders["ECO"],
			initialFen = initialFen,
			moves = GameReplay.replay(initialFen, vMoves, vClocks),
		)
	}
}
