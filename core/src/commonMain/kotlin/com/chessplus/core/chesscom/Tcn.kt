package com.chessplus.core.chesscom

import com.chessplus.core.model.Move
import com.chessplus.core.model.PieceType
import com.chessplus.core.model.Square

/**
 * Décodeur du format TCN, utilisé par Chess.com pour transmettre la liste des coups d'une partie.
 *
 * Chaque coup tient sur deux caractères : la case de départ puis la case d'arrivée, numérotées
 * de 0 (a1) à 63 (h8) dans l'alphabet [kAlphabet]. Une case d'arrivée au-delà de 63 code une
 * promotion : pièce choisie et direction (prise à gauche, poussée, prise à droite).
 */
object Tcn {
	/** Alphabet du format : le rang d'un caractère est la valeur qu'il code. */
	private const val kAlphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?{~}(^)[_]@#$,./&-*++="

	/** Pièces de promotion, dans l'ordre du format (dame, cavalier, tour, fou). */
	private val kPromotionPieces = listOf(PieceType.Queen, PieceType.Knight, PieceType.Rook, PieceType.Bishop)

	/**
	 * Décode une liste de coups TCN.
	 *
	 * @param inMoves liste de coups au format TCN (deux caractères par coup).
	 * @return les coups, dans l'ordre de la partie.
	 * @throws IllegalArgumentException si la chaîne n'est pas du TCN valide.
	 */
	fun decode(inMoves: String): List<Move> {
		val vText = inMoves.trim()
		require(vText.length % 2 == 0) { "Liste de coups TCN de longueur impaire" }
		return vText.chunked(2).map { decodeMove(it[0], it[1]) }
	}

	/**
	 * Décode un coup TCN.
	 *
	 * @param inFrom caractère de la case de départ.
	 * @param inTo caractère de la case d'arrivée (ou de la promotion).
	 * @return le coup.
	 */
	private fun decodeMove(inFrom: Char, inTo: Char): Move {
		val vFrom = kAlphabet.indexOf(inFrom)
		var vTo = kAlphabet.indexOf(inTo)
		require(vFrom in 0..63 && vTo >= 0) { "Coup TCN invalide : $inFrom$inTo" }
		var vPromotion: PieceType? = null
		if (vTo > 63) {
			val vPiece = (vTo - 64) / 3
			require(vPiece < kPromotionPieces.size) { "Promotion TCN invalide : $inFrom$inTo" }
			vPromotion = kPromotionPieces[vPiece]
			// Case d'arrivée : rangée suivante (blancs) ou précédente (noirs), colonne décalée de -1, 0 ou +1.
			vTo = vFrom + (if (vFrom < 16) -8 else 8) + (vTo - 1) % 3 - 1
		}
		require(vTo in 0..63) { "Coup TCN invalide : $inFrom$inTo" }
		return Move(Square(vFrom), Square(vTo), vPromotion)
	}
}
