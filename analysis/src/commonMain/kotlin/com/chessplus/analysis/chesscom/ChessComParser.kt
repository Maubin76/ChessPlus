package com.chessplus.analysis.chesscom

import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.chesscom.Tcn
import com.chessplus.core.rules.kStandardFen
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/**
 * Erreur de récupération d'une partie. L'application en affiche le texte selon son type.
 */
sealed class ChessComException(inMessage: String, inCause: Throwable? = null) : Exception(inMessage, inCause) {
	/**
	 * La partie n'existe pas, ou n'est pas publique.
	 *
	 * @property id identifiant demandé.
	 */
	class NotFound(val id: Long) : ChessComException("Partie $id introuvable sur Chess.com")

	/** Chess.com n'a pas pu être joint. */
	class Network(inCause: Throwable) : ChessComException("Impossible de joindre Chess.com", inCause)

	/** La partie n'est pas encore terminée. */
	class NotFinished : ChessComException("La partie n'est pas encore terminée")

	/**
	 * Variante non prise en charge.
	 *
	 * @property variant nom de la variante donné par Chess.com.
	 */
	class Variant(val variant: String) : ChessComException("Variante non prise en charge : $variant")

	/** Réponse de Chess.com illisible. */
	class Unreadable(inCause: Throwable? = null) : ChessComException("Réponse de Chess.com illisible", inCause)

	/**
	 * Le pseudo n'existe pas sur Chess.com.
	 *
	 * @property username pseudo demandé.
	 */
	class PlayerNotFound(val username: String) : ChessComException("Aucun joueur « $username » sur Chess.com")
}

/**
 * Lecture des réponses JSON de Chess.com (archives de l'API publique, partie de l'adresse interne).
 */
object ChessComParser {
	/** Lecteur JSON tolérant : champs inconnus ignorés. */
	private val kJson = Json { ignoreUnknownKeys = true }

	/**
	 * Lit une archive mensuelle.
	 *
	 * @param inBody réponse JSON d'une archive.
	 * @return les parties d'échecs classiques de l'archive.
	 * @throws ChessComException.Unreadable si la réponse est illisible.
	 */
	fun parseArchive(inBody: String): List<ArchiveGame> = readable {
		val vGames = kJson.parseToJsonElement(inBody).jsonObject.array("games") ?: return@readable emptyList()
		vGames.mapNotNull { vElement -> vElement.asObject()?.let { ArchiveGame.fromJson(it) } }
	}

	/**
	 * Lit la liste des archives mensuelles d'un joueur.
	 *
	 * @param inBody réponse JSON de la liste.
	 * @return les adresses des archives, de la plus ancienne à la plus récente.
	 * @throws ChessComException.Unreadable si la réponse est illisible.
	 */
	fun parseArchiveList(inBody: String): List<String> = readable {
		val vArchives = kJson.parseToJsonElement(inBody).jsonObject.array("archives") ?: throw IllegalArgumentException("Champ « archives » absent")
		vArchives.map { (it as JsonPrimitive).content }
	}

	/**
	 * Construit une partie à partir de la réponse de l'adresse interne de Chess.com.
	 *
	 * @param inBody réponse JSON.
	 * @param inKind type de partie demandé.
	 * @return la partie, coups rejoués et vérifiés.
	 * @throws ChessComException si la partie ne peut pas être analysée.
	 */
	fun parseGame(inBody: String, inKind: GameKind): Game = readable {
		val vRoot = kJson.parseToJsonElement(inBody).jsonObject
		val vGame = vRoot.requireChild("game")
		if (!vGame.boolean("isFinished", true)) {
			throw ChessComException.NotFinished()
		}
		val vType = vGame.text("type", "chess")
		if (vType != "chess") {
			throw ChessComException.Variant(vGame.text("typeName", vType))
		}
		val vHeaders = vGame.requireChild("pgnHeaders")
		val vTitles = playerTitles(vRoot.child("players"))
		val vInitialFen = vHeaders.text("FEN").ifEmpty { kStandardFen }
		val vClocks = vGame.text("moveTimestamps").split(',').mapNotNull { it.trim().toIntOrNull() }
		val vMoveList = vGame.text("moveList").ifEmpty { throw IllegalArgumentException("Champ « moveList » absent") }
		val vMoves = GameReplay.replay(vInitialFen, Tcn.decode(vMoveList).map { it.toUci() }, vClocks)
		val vId = vGame.text("id").toLongOrNull() ?: throw IllegalArgumentException("Champ « id » absent")
		Game(
			id = vId,
			url = "https://www.chess.com/game/${inKind.path}/$vId",
			white = player(vHeaders, "White", vTitles),
			black = player(vHeaders, "Black", vTitles),
			result = vHeaders.text("Result", "*"),
			termination = vHeaders.text("Termination").ifEmpty { null },
			date = vHeaders.text("Date").ifEmpty { null },
			timeControl = vHeaders.text("TimeControl").ifEmpty { null },
			eco = vHeaders.text("ECO").ifEmpty { null },
			initialFen = vInitialFen,
			moves = vMoves,
		)
	}

	/**
	 * Exécute une lecture : toute erreur autre qu'une [ChessComException] devient une réponse illisible.
	 */
	private inline fun <T> readable(inBlock: () -> T): T = try {
		inBlock()
	} catch (vError: ChessComException) {
		throw vError
	} catch (vError: Exception) {
		throw ChessComException.Unreadable(vError)
	}

	/**
	 * Lit un joueur dans les en-têtes PGN.
	 *
	 * @param inHeaders en-têtes PGN de la partie.
	 * @param inColor « White » ou « Black ».
	 * @param inTitles titres des joueurs, par pseudo en minuscules.
	 * @return le joueur.
	 */
	private fun player(inHeaders: JsonObject, inColor: String, inTitles: Map<String, String>): Player {
		val vName = inHeaders.text(inColor, "?")
		val vRating = inHeaders.integer("${inColor}Elo").takeIf { it > 0 }
		return Player(vName, vRating, inTitles[vName.lowercase()])
	}

	/**
	 * Lit les titres des joueurs (« GM »...) dans le bloc « players » de la réponse.
	 *
	 * @param inPlayers bloc « players » (joueurs « top » et « bottom »), ou null.
	 * @return les titres, par pseudo en minuscules.
	 */
	private fun playerTitles(inPlayers: JsonObject?): Map<String, String> {
		if (inPlayers == null) return emptyMap()
		return listOf("top", "bottom").mapNotNull { inPlayers.child(it) }.mapNotNull { vPlayer ->
			val vTitle = vPlayer.text("chessTitle").ifEmpty { return@mapNotNull null }
			vPlayer.text("username").lowercase() to vTitle
		}.toMap()
	}
}
