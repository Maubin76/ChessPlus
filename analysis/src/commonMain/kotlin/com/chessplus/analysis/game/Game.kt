package com.chessplus.analysis.game

/**
 * Joueur d'une partie.
 *
 * @property name pseudo Chess.com.
 * @property rating classement au moment de la partie, ou null s'il n'est pas connu.
 * @property title titre FIDE (« GM », « IM »...), ou null.
 */
data class Player(val name: String, val rating: Int?, val title: String?)

/**
 * Coup joué, avec la position obtenue.
 *
 * @property ply numéro du demi-coup, à partir de 1.
 * @property uci coup en notation UCI (« e2e4 »), donné au moteur.
 * @property san coup en notation algébrique, lettres anglaises (« Nf3 »), comme dans `:core`.
 * @property fenAfter position après le coup.
 * @property clockTenths temps restant au joueur après le coup (dixièmes de seconde), ou null.
 */
data class GameMove(val ply: Int, val uci: String, val san: String, val fenAfter: String, val clockTenths: Int?) {
	/** Vrai si le coup est joué par les blancs. */
	val isWhite: Boolean
		get() = ply % 2 == 1
}

/**
 * Partie complète, prête à être analysée.
 *
 * @property id identifiant Chess.com.
 * @property url lien de la partie sur Chess.com.
 * @property white joueur des blancs.
 * @property black joueur des noirs.
 * @property result résultat (« 1-0 », « 0-1 », « 1/2-1/2 »).
 * @property termination fin de partie décrite par Chess.com (« Hikaru won on time »), ou null.
 * @property date date de la partie (« 2026.12.09 »), ou null.
 * @property timeControl cadence (« 180 », « 600+5 »), ou null.
 * @property eco code ECO de l'ouverture, ou null.
 * @property initialFen position de départ.
 * @property moves coups joués.
 */
data class Game(
	val id: Long,
	val url: String,
	val white: Player,
	val black: Player,
	val result: String,
	val termination: String?,
	val date: String?,
	val timeControl: String?,
	val eco: String?,
	val initialFen: String,
	val moves: List<GameMove>,
)

/**
 * Indique si les blancs ont le trait dans une position.
 *
 * @param inFen position.
 * @return vrai si les blancs ont le trait.
 */
fun whiteToMove(inFen: String): Boolean = inFen.split(' ').getOrNull(1) != "b"
