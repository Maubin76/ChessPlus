package com.chessplus.analysis.review

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.move.MoveList
import java.io.Reader

/**
 * Construction du livre d'ouvertures à partir des fichiers de Lichess, avec chesslib (lecture de la
 * notation algébrique des lignes de la théorie).
 */
object OpeningBookLoader {
	/** Coup numéroté (« 1. », « 12... ») à ignorer dans les lignes PGN. */
	private val kMoveNumber = Regex("""^\d+\.+$""")

	/**
	 * Construit le livre à partir des fichiers de Lichess (colonnes eco, name, pgn avec en-tête).
	 *
	 * @param inReaders contenus des fichiers.
	 * @return le livre.
	 */
	fun load(inReaders: List<Reader>): OpeningBook {
		val vPositions = HashMap<String, Opening?>()
		for (vReader in inReaders) {
			vReader.buffered().useLines { vLines ->
				vLines.drop(1).filter { it.isNotBlank() }.forEach { vLine ->
					val vColumns = vLine.split('\t')
					if (vColumns.size >= 3) addLine(vPositions, Opening(vColumns[0], vColumns[1]), vColumns[2])
				}
			}
		}
		return OpeningBook(vPositions)
	}

	/**
	 * Ajoute les positions d'une ligne de la théorie.
	 *
	 * @param inPositions positions déjà connues, complétées.
	 * @param inOpening ouverture à laquelle aboutit la ligne.
	 * @param inPgn coups de la ligne (« 1. e4 c5 2. c3 »).
	 */
	private fun addLine(inPositions: HashMap<String, Opening?>, inOpening: Opening, inPgn: String) {
		val vBoard = Board()
		val vMoves = MoveList()
		val vSans = inPgn.split(' ').filter { it.isNotBlank() && !kMoveNumber.matches(it) }
		vSans.forEachIndexed { vIndex, vSan ->
			// Rejeu complet : chesslib lit la notation sur un échiquier partagé par toutes les listes du fil.
			vMoves.addSanMove(vSan, true, true)
			vBoard.doMove(vMoves.last())
			val vKey = OpeningBook.key(vBoard.fen)
			if (vIndex == vSans.lastIndex) {
				inPositions[vKey] = inOpening
			} else if (vKey !in inPositions) {
				inPositions[vKey] = null
			}
		}
	}
}
