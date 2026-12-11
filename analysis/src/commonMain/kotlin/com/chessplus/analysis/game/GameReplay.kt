package com.chessplus.analysis.game

import com.chessplus.core.model.Move
import com.chessplus.core.rules.ChessRules
import com.chessplus.core.rules.defaultChessRules
import com.chessplus.core.rules.san

/**
 * Rejoue une suite de coups UCI depuis une position et calcule la notation algébrique et la
 * position après chaque coup, en vérifiant leur légalité, avec les règles de `:core`.
 */
object GameReplay {
	/**
	 * Rejoue les coups d'une partie.
	 *
	 * @param inInitialFen position de départ.
	 * @param inUciMoves coups en notation UCI.
	 * @param inClocks temps restant après chaque coup (dixièmes de seconde), éventuellement vide.
	 * @param inRules règles des échecs.
	 * @return les coups complétés, dans l'ordre de la partie.
	 * @throws IllegalArgumentException si un coup est illégal.
	 */
	fun replay(inInitialFen: String, inUciMoves: List<String>, inClocks: List<Int> = emptyList(), inRules: ChessRules = defaultChessRules()): List<GameMove> {
		val vPosition = inRules.positionFromFen(inInitialFen)
		// Numérotation des demi-coups : une partie qui commence aux noirs démarre au demi-coup 2.
		val vFirstPly = if (whiteToMove(inInitialFen)) 1 else 2
		return inUciMoves.mapIndexed { vIndex, vUci ->
			val vMove = Move.fromUci(vUci)
			require(vPosition.isLegal(vMove)) { "Coup illégal à la position ${vPosition.fen()} : $vUci" }
			val vSan = vPosition.san(vMove)
			vPosition.play(vMove)
			GameMove(vFirstPly + vIndex, vUci, vSan, vPosition.fen(), inClocks.getOrNull(vIndex))
		}
	}

	/**
	 * Convertit une suite de coups UCI en notation algébrique depuis une position, en s'arrêtant au
	 * premier coup illégal.
	 *
	 * @param inFen position de départ.
	 * @param inUciMoves coups en notation UCI.
	 * @param inMax nombre maximal de coups convertis.
	 * @param inRules règles des échecs.
	 * @return les coups en notation algébrique.
	 */
	fun sanLine(inFen: String, inUciMoves: List<String>, inMax: Int = Int.MAX_VALUE, inRules: ChessRules = defaultChessRules()): List<String> {
		val vPosition = inRules.positionFromFen(inFen)
		val vSans = ArrayList<String>()
		for (vUci in inUciMoves.take(inMax)) {
			val vMove = runCatching { Move.fromUci(vUci) }.getOrNull() ?: break
			if (!vPosition.isLegal(vMove)) break
			vSans.add(vPosition.san(vMove))
			vPosition.play(vMove)
		}
		return vSans
	}
}
