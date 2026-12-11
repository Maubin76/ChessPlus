package com.chessplus.analysis.review

import com.chessplus.analysis.game.Game

/**
 * Ouverture nommée.
 *
 * @property eco code ECO (« B22 »).
 * @property name nom anglais de l'ouverture (« Sicilian Defense: Alapin Variation »).
 */
data class Opening(val eco: String, val name: String)

/**
 * Livre d'ouvertures : positions connues de la théorie, construit à partir de la base libre
 * de Lichess (github.com/lichess-org/chess-openings, licence CC0), fichiers a.tsv à e.tsv, lus par
 * [OpeningBookLoader].
 *
 * Les positions sont comparées sans les compteurs de coups (quatre premiers champs de la FEN),
 * pour reconnaître une même position atteinte par un ordre de coups différent.
 *
 * @property positions positions de la théorie, avec l'ouverture qui y aboutit (null pour une position intermédiaire).
 */
class OpeningBook(private val positions: Map<String, Opening?>) {
	companion object {
		/**
		 * Clé d'une position : FEN sans les compteurs de coups.
		 *
		 * @param inFen position.
		 * @return la clé.
		 */
		fun key(inFen: String): String = inFen.split(' ').take(4).joinToString(" ")
	}

	/** Nombre de positions connues. */
	val size: Int
		get() = positions.size

	/**
	 * Retourne les positions de la théorie dont une analyse légère suffit : celles qui précèdent la
	 * dernière position atteinte par un coup théorique (les coups théoriques de tête de partie, comme
	 * dans [GameReviewer]). La dernière est exclue : elle sert à juger le premier coup hors théorie.
	 *
	 * @param inGame partie.
	 * @return les positions (nombre de demi-coups joués), de 0 au nombre de coups théoriques - 1.
	 */
	fun lightPositions(inGame: Game): Set<Int> {
		val vBookMoves = inGame.moves.takeWhile { contains(it.fenAfter) }.size
		return (0 until vBookMoves).toSet()
	}

	/**
	 * Indique si une position fait partie de la théorie.
	 *
	 * @param inFen position.
	 * @return vrai si la position est connue.
	 */
	fun contains(inFen: String): Boolean = key(inFen) in positions

	/**
	 * Ouverture qui aboutit à une position.
	 *
	 * @param inFen position.
	 * @return l'ouverture, ou null si la position n'est pas nommée.
	 */
	fun opening(inFen: String): Opening? = positions[key(inFen)]
}
