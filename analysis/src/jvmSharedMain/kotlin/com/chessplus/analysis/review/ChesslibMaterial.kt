package com.chessplus.analysis.review

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.PieceType
import com.github.bhlangonijr.chesslib.Side
import com.github.bhlangonijr.chesslib.Square

/**
 * Implémentation de [MaterialRules] de la plateforme : chesslib.
 */
actual fun defaultMaterialRules(): MaterialRules = ChesslibMaterial

/**
 * Valeur du matériel et détection des sacrifices avec chesslib (estimation statique, un seul échange :
 * le moteur a déjà vérifié que le coup est bon).
 */
object ChesslibMaterial : MaterialRules {
	/** Matériel minimal (en pions) que l'adversaire doit pouvoir gagner pour parler de sacrifice. */
	private const val kSacrificeThreshold = 2

	/**
	 * Valeur d'une pièce en pions (le roi ne peut pas être pris : valeur arbitraire élevée).
	 *
	 * @param inPiece pièce.
	 * @return la valeur.
	 */
	fun value(inPiece: Piece): Int = when (inPiece.pieceType) {
		PieceType.PAWN -> 1
		PieceType.KNIGHT, PieceType.BISHOP -> 3
		PieceType.ROOK -> 5
		PieceType.QUEEN -> 9
		PieceType.KING -> 100
		else -> 0
	}

	/**
	 * Voir [MaterialRules.isSacrifice].
	 */
	override fun isSacrifice(inFenBefore: String, inUci: String, inFenAfter: String): Boolean {
		val vBefore = Board().apply { loadFromFen(inFenBefore) }
		val vMover = vBefore.sideToMove
		val vDestination = Square.valueOf(inUci.substring(2, 4).uppercase())
		val vJustCaptured = value(vBefore.getPiece(vDestination)).takeIf { it < 100 } ?: 0
		val vAfter = Board().apply { loadFromFen(inFenAfter) }
		// Après le coup, l'adversaire est au trait : seules ses prises légales comptent (pas de pièce clouée).
		val vLegalCaptures = vAfter.legalMoves().groupBy({ it.to }, { it.from })
		return Square.entries.any { vSquare ->
			val vGain = exposedGain(vAfter, vSquare, vMover, vLegalCaptures[vSquare].orEmpty()) - vJustCaptured
			// Pièce déplacée, ou pièce restée en place qui n'était pas en prise avant le coup.
			vGain >= kSacrificeThreshold && (vSquare == vDestination || exposedGain(vBefore, vSquare, vMover) < kSacrificeThreshold)
		}
	}

	/**
	 * Matériel que l'adversaire gagne en prenant une pièce (estimation sur un seul échange).
	 *
	 * @param inBoard position.
	 * @param inSquare case de la pièce.
	 * @param inOwner camp de la pièce.
	 * @param inAttackers cases des pièces adverses qui peuvent prendre, ou null pour toutes celles
	 * qui attaquent la case (position où l'adversaire n'est pas au trait).
	 * @return le gain de l'adversaire en pions, 0 si la case ne porte pas une pièce d'au moins
	 * un cavalier du camp donné, ou si elle n'est pas attaquée.
	 */
	private fun exposedGain(inBoard: Board, inSquare: Square, inOwner: Side, inAttackers: List<Square>? = null): Int {
		if (inSquare == Square.NONE) return 0
		val vPiece = inBoard.getPiece(inSquare)
		if (vPiece == Piece.NONE || vPiece.pieceSide != inOwner || value(vPiece) !in 3..9) return 0
		val vAttackers = inAttackers ?: inBoard.squareAttackedBy(inSquare, inOwner.flip()).let { vBits ->
			Square.entries.filter { it != Square.NONE && vBits and it.bitboard != 0L }
		}
		if (vAttackers.isEmpty()) return 0
		val vCheapest = vAttackers.minOf { value(inBoard.getPiece(it)) }
		val vDefended = inBoard.squareAttackedBy(inSquare, inOwner) != 0L
		return if (vDefended) value(vPiece) - vCheapest else value(vPiece)
	}

	/**
	 * Voir [MaterialRules.isRecapture].
	 */
	override fun isRecapture(inPreviousUci: String?, inFenBeforePrevious: String?, inUci: String): Boolean {
		if (inPreviousUci == null || inFenBeforePrevious == null) return false
		val vSquare = inPreviousUci.substring(2, 4)
		if (inUci.substring(2, 4) != vSquare) return false
		val vBoard = Board().apply { loadFromFen(inFenBeforePrevious) }
		val vTaken = vBoard.getPiece(Square.valueOf(vSquare.uppercase()))
		return vTaken != Piece.NONE && vTaken.pieceSide != vBoard.sideToMove
	}

	/**
	 * Voir [MaterialRules.isInCheck].
	 */
	override fun isInCheck(inFen: String): Boolean = Board().apply { loadFromFen(inFen) }.isKingAttacked
}
