package com.chessplus.analysis.chesscom

import com.chessplus.analysis.game.Game
import com.chessplus.core.chesscom.GameKind
import com.chessplus.core.chesscom.GameReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/**
 * Client de Chess.com (repris d'AnalyzePlus). Seul l'en-tête User-Agent de l'application est envoyé :
 * jamais d'adresse e-mail ni de donnée personnelle.
 *
 * - Dernières parties d'un joueur : API publique officielle (`api.chess.com/pub`), archives mensuelles.
 * - Partie à partir de son seul identifiant : adresse interne `chess.com/callback/{live|daily}/game/{id}`,
 *   celle du site web. Elle n'est pas documentée et peut changer.
 *
 * @property userAgent en-tête User-Agent envoyé à Chess.com.
 */
class ChessComClient(private val userAgent: String = kDefaultUserAgent) {
	companion object {
		/** User-Agent par défaut. */
		const val kDefaultUserAgent = "ChessPlus (Android)"

		/** Adresse de base des parties. */
		private const val kCallbackUrl = "https://www.chess.com/callback"

		/** Adresse de base de l'API publique. */
		private const val kApiUrl = "https://api.chess.com/pub/player"

		/** Délai de connexion et de lecture (millisecondes). */
		private const val kTimeoutMs = 15_000

		/** Nombre de parties récentes visé : on remonte les mois jusqu'à l'atteindre. */
		const val kRecentCount = 30

		/** Nombre maximal de mois lus pour les parties récentes. */
		private const val kMaxMonths = 3
	}

	/**
	 * Récupère les dernières parties terminées d'un joueur, les plus récentes d'abord : le mois en
	 * cours, puis les précédents tant qu'il en manque (au plus [kMaxMonths] mois).
	 *
	 * @param inUsername pseudo Chess.com.
	 * @return au plus [kRecentCount] parties.
	 * @throws ChessComException si le joueur n'existe pas ou si Chess.com ne répond pas.
	 */
	suspend fun fetchRecentGames(inUsername: String): List<ArchiveGame> = withContext(Dispatchers.IO) {
		val vName = URLEncoder.encode(inUsername.trim().lowercase(), "UTF-8")
		val vArchivesBody = download("$kApiUrl/$vName/games/archives") ?: throw ChessComException.PlayerNotFound(inUsername.trim())
		val vArchives = ChessComParser.parseArchiveList(vArchivesBody)
		val vGames = ArrayList<ArchiveGame>()
		for (vArchive in vArchives.asReversed().take(kMaxMonths)) {
			val vBody = download(vArchive) ?: continue
			vGames += ChessComParser.parseArchive(vBody)
			if (vGames.size >= kRecentCount) break
		}
		vGames.sortedByDescending { it.endTime }.take(kRecentCount)
	}

	/**
	 * Récupère une partie. Si son type n'est pas connu (identifiant seul), la partie en direct
	 * est cherchée d'abord, puis la partie par correspondance.
	 *
	 * @param inReference référence de la partie.
	 * @return la partie, coups rejoués et vérifiés.
	 * @throws ChessComException si la partie est introuvable, inaccessible ou non analysable.
	 */
	suspend fun fetchGame(inReference: GameReference): Game = withContext(Dispatchers.IO) {
		val vKinds = inReference.kind?.let { listOf(it) } ?: GameKind.entries
		for (vKind in vKinds) {
			val vBody = download("$kCallbackUrl/${vKind.path}/game/${inReference.id}") ?: continue
			return@withContext ChessComParser.parseGame(vBody, vKind)
		}
		throw ChessComException.NotFound(inReference.id)
	}

	/**
	 * Télécharge une page JSON.
	 *
	 * @param inUrl adresse.
	 * @return le contenu, ou null si la page n'existe pas (404).
	 * @throws ChessComException.Network en cas d'erreur réseau ou de réponse inattendue.
	 */
	private fun download(inUrl: String): String? {
		val vConnection = URI(inUrl).toURL().openConnection() as HttpURLConnection
		try {
			vConnection.connectTimeout = kTimeoutMs
			vConnection.readTimeout = kTimeoutMs
			vConnection.setRequestProperty("User-Agent", userAgent)
			vConnection.setRequestProperty("Accept", "application/json")
			return when (val vCode = vConnection.responseCode) {
				HttpURLConnection.HTTP_OK -> vConnection.inputStream.bufferedReader().use { it.readText() }
				HttpURLConnection.HTTP_NOT_FOUND -> null
				else -> throw ChessComException.Network(IOException("Réponse HTTP $vCode"))
			}
		} catch (vError: IOException) {
			throw ChessComException.Network(vError)
		} finally {
			vConnection.disconnect()
		}
	}
}
