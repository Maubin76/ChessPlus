package com.chessplus.analysis.retry

import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.analysis.review.WinChances
import com.chessplus.analysis.review.forSide

/**
 * Position à rejouer : un coup du joueur classé gaffe, erreur ou occasion manquée.
 *
 * @property moveIndex indice du coup fautif dans la partie.
 * @property fen position avant le coup fautif (le joueur a le trait).
 * @property white vrai si le joueur a les blancs.
 * @property playedSan coup joué dans la partie, en notation algébrique.
 * @property playedClass classification du coup joué.
 * @property bestMove meilleur coup selon le moteur, en notation UCI.
 * @property goodMoves coups acceptés d'emblée : le meilleur, et la deuxième ligne du moteur si elle
 * est presque aussi bonne.
 * @property bestPoints points attendus du joueur avec le meilleur coup (0 à 1).
 */
data class RetryItem(
	val moveIndex: Int,
	val fen: String,
	val white: Boolean,
	val playedSan: String,
	val playedClass: MoveClass,
	val bestMove: String,
	val goodMoves: Set<String>,
	val bestPoints: Double,
)

/**
 * Logique de « Réessayer ses erreurs » (mode « Mes erreurs »), indépendante de l'écran : choix des
 * positions et validation d'un coup. Les coups légaux et leur exécution passent par les règles de `:core`.
 */
object Retry {
	/** Classifications à rejouer. */
	val kRetryClasses = setOf(MoveClass.Blunder, MoveClass.Mistake, MoveClass.Miss)

	/**
	 * Perte maximale de points attendus d'un coup accepté : celle d'un coup « excellent ». Un coup
	 * presque aussi bon que celui du moteur compte comme trouvé.
	 */
	const val kMaxLoss = 0.02

	/**
	 * Positions à rejouer pour un joueur, dans l'ordre de la partie.
	 *
	 * @param inGame partie.
	 * @param inAnalysis analyse de chaque position.
	 * @param inReview bilan.
	 * @param inWhite vrai pour rejouer les erreurs des blancs, faux pour celles des noirs.
	 * @return les positions à rejouer.
	 */
	fun items(inGame: Game, inAnalysis: List<PositionAnalysis>, inReview: GameReview, inWhite: Boolean): List<RetryItem> =
		inReview.moves.filter { it.moveClass in kRetryClasses && inGame.moves[it.moveIndex].isWhite == inWhite }.mapNotNull { vReview ->
			val vBefore = inAnalysis.getOrNull(vReview.moveIndex) ?: return@mapNotNull null
			val vBest = vBefore.bestMove ?: return@mapNotNull null
			val vBestPoints = WinChances.expectedPoints(vBefore.score.forSide(inWhite))
			// Deuxième ligne du moteur acceptée si elle perd moins qu'un coup « excellent ».
			val vGood = vBefore.lines.filter { vLine ->
				vLine.pv.isNotEmpty() && vBestPoints - WinChances.expectedPoints(vLine.score.forSide(inWhite)) <= kMaxLoss
			}.map { it.pv.first() }.toSet() + vBest
			RetryItem(
				moveIndex = vReview.moveIndex,
				fen = if (vReview.moveIndex == 0) inGame.initialFen else inGame.moves[vReview.moveIndex - 1].fenAfter,
				white = inWhite,
				playedSan = inGame.moves[vReview.moveIndex].san,
				playedClass = vReview.moveClass,
				bestMove = vBest,
				goodMoves = vGood,
				bestPoints = vBestPoints,
			)
		}

	/**
	 * Camp du joueur dans une partie : celui de son pseudo, sinon le camp vu en bas de l'échiquier.
	 *
	 * @param inGame partie.
	 * @param inUsername pseudo des réglages, vide si inconnu.
	 * @param inFlipped vrai si l'échiquier est vu du côté des noirs.
	 * @return vrai pour les blancs.
	 */
	fun userWhite(inGame: Game, inUsername: String, inFlipped: Boolean): Boolean {
		val vName = inUsername.trim()
		return when {
			vName.isNotEmpty() && inGame.white.name.equals(vName, ignoreCase = true) -> true
			vName.isNotEmpty() && inGame.black.name.equals(vName, ignoreCase = true) -> false
			else -> !inFlipped
		}
	}

	/**
	 * Indique si un coup hors des coups acceptés d'emblée est quand même bon, d'après l'évaluation
	 * de la position obtenue.
	 *
	 * @param inItem position rejouée.
	 * @param inScoreAfter évaluation après le coup, du point de vue du camp au trait (l'adversaire).
	 * @return vrai si le coup perd au plus [kMaxLoss] point attendu par rapport au meilleur.
	 */
	fun isGoodEnough(inItem: RetryItem, inScoreAfter: Score): Boolean =
		inItem.bestPoints - WinChances.expectedPoints(inScoreAfter.flip()) <= kMaxLoss
}
