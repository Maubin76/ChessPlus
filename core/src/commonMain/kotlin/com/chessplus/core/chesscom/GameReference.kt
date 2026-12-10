package com.chessplus.core.chesscom

/**
 * Type de partie Chess.com : la partie en direct et la partie par correspondance ont des
 * identifiants indépendants, servis par deux adresses différentes.
 */
enum class GameKind(val path: String) {
	/** Partie en direct (blitz, rapide, bullet...). */
	Live("live"),

	/** Partie par correspondance (« Daily »). */
	Daily("daily"),
}

/**
 * Référence d'une partie Chess.com, extraite d'un identifiant seul ou d'un lien.
 *
 * @property id identifiant numérique de la partie.
 * @property kind type de partie, ou null si l'identifiant seul ne permet pas de le connaître.
 */
data class GameReference(val id: Long, val kind: GameKind?) {
	companion object {
		/** Identifiant seul : uniquement des chiffres (avec espaces autour éventuels). */
		private val kIdOnly = Regex("""^\s*(\d{4,})\s*$""")

		/**
		 * Lien Chess.com, y compris au milieu d'un texte partagé. Formes reconnues :
		 * game/live/ID, game/daily/ID, live/game/ID, daily/game/ID, analysis/game/live/ID, game/ID.
		 */
		private val kLink = Regex("""chess\.com/(?:[a-z]{2}/)?(?:analysis/)?(?:game/(live|daily)/|(live|daily)/game/|game/)(\d+)""", RegexOption.IGNORE_CASE)

		/**
		 * Extrait la référence d'une partie d'un identifiant ou d'un texte contenant un lien.
		 *
		 * @param inText saisie de l'utilisateur ou texte partagé par une autre application.
		 * @return la référence, ou null si le texte ne contient ni identifiant ni lien de partie.
		 */
		fun parse(inText: String): GameReference? {
			kIdOnly.find(inText)?.let { return GameReference(it.groupValues[1].toLong(), null) }
			val vMatch = kLink.find(inText) ?: return null
			val vKindName = vMatch.groupValues[1].ifEmpty { vMatch.groupValues[2] }.lowercase()
			val vKind = GameKind.entries.firstOrNull { it.path == vKindName }
			return vMatch.groupValues[3].toLongOrNull()?.let { GameReference(it, vKind) }
		}
	}
}
