package com.chessplus.app.analysis

import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.PositionAnalysis

/**
 * Variante explorée sur l'écran d'analyse : une partie à part entière, faite des coups de la partie
 * jusqu'à l'embranchement puis des coups joués sur l'échiquier, analysée et classée comme la partie
 * (bilan, classifications, flèches et commentaire s'y appliquent tels quels).
 *
 * @property branchPly demi-coups de la partie communs à la variante (la variante s'en écarte au coup suivant).
 * @property game partie de la variante (coups de la partie jusqu'à l'embranchement, puis ceux de la variante).
 * @property analysis analyses déjà calculées, de la position de départ à la dernière analysée (dans l'ordre, sans trou).
 * @property review bilan des coups déjà analysés (coups dont les positions avant et après le sont), ou null.
 */
data class Variant(val branchPly: Int, val game: Game, val analysis: List<PositionAnalysis>, val review: GameReview? = null) {
	/** Vrai si toutes les positions de la variante sont analysées. */
	val complete: Boolean
		get() = analysis.size == game.moves.size + 1

	/** Demi-coup de la dernière position de la variante. */
	val lastPly: Int
		get() = game.moves.size
}

/**
 * Résultat d'un coup joué sur l'échiquier de l'analyse.
 *
 * @property variant variante affichée, ou null si le coup suit la partie.
 * @property ply position à afficher (nombre de demi-coups joués).
 */
data class VariantStep(val variant: Variant?, val ply: Int)

/** Classifications pour lesquelles le coup joué est au moins aussi bon que celui du moteur. */
val kTopClasses = setOf(MoveClass.Brilliant, MoveClass.Great, MoveClass.Best, MoveClass.Book)

/**
 * Suite du moteur à jouer depuis le commentaire d'un coup.
 *
 * @property startPly position d'où part la suite (avant le coup pour un coup imparfait, après sinon).
 * @property moves coups de la suite, en notation UCI.
 */
data class BestLine(val startPly: Int, val moves: List<String>)

/**
 * Règles des variantes : coup joué, embranchement, bilan des coups analysés.
 */
object Variants {
	/** Demi-coups de la suite jouée depuis le commentaire. */
	const val kBestLineMoves = 4

	/**
	 * Suite décrite par le commentaire du coup qui mène à la position [inPly] : la meilleure suite depuis la
	 * position avant le coup s'il est imparfait, la suite prévue depuis la position obtenue sinon ; au plus
	 * [kBestLineMoves] demi-coups. Null pour la position de départ, un coup pas encore classé ou sans suite.
	 */
	fun bestLine(inAnalysis: List<PositionAnalysis>, inReview: GameReview?, inPly: Int): BestLine? {
		if (inPly < 1) return null
		val vClass = inReview?.moves?.getOrNull(inPly - 1)?.moveClass ?: return null
		val vStart = if (vClass in kTopClasses) inPly else inPly - 1
		val vMoves = inAnalysis.getOrNull(vStart)?.lines?.firstOrNull()?.pv.orEmpty().take(kBestLineMoves)
		return if (vMoves.isEmpty()) null else BestLine(vStart, vMoves)
	}

	/**
	 * Joue le coup [inUci] dans la position [inPly] de la partie affichée (la variante [inVariant] si elle
	 * existe, sinon la partie [inGame]). Un coup qui suit la ligne affichée avance simplement ; un coup qui
	 * ramène sur la partie quitte la variante ; sinon la variante est créée ou prolongée (les coups qui
	 * suivaient la position sont remplacés). Les analyses des positions communes sont gardées : celles de la
	 * partie ([inGameAnalysis]) pour les positions jusqu'à l'embranchement.
	 *
	 * @throws IllegalArgumentException si le coup est illégal.
	 */
	fun play(inGame: Game, inGameAnalysis: List<PositionAnalysis>, inVariant: Variant?, inPly: Int, inUci: String): VariantStep {
		val vShown = inVariant?.game ?: inGame
		if (vShown.moves.getOrNull(inPly)?.uci == inUci) return VariantStep(inVariant, inPly + 1)
		val vMoves = vShown.moves.take(inPly).map { it.uci } + inUci
		val vMain = inGame.moves.map { it.uci }
		if (vMoves.size <= vMain.size && vMain.subList(0, vMoves.size) == vMoves) return VariantStep(null, vMoves.size)
		val vBranch = vMoves.zip(vMain).takeWhile { (vA, vB) -> vA == vB }.size
		// Pendules seulement pour les coups de la partie : ceux de la variante n'en ont pas.
		val vVariantMoves = GameReplay.replay(inGame.initialFen, vMoves).mapIndexed { vIndex, vMove ->
			vMove.copy(clockTenths = if (vIndex < vBranch) inGame.moves[vIndex].clockTenths else null)
		}
		// Analyses gardées : positions communes à l'ancienne ligne affichée (jusqu'à la position du coup).
		val vKnown = inVariant?.analysis ?: inGameAnalysis
		val vKept = vKnown.take(minOf(vKnown.size, inPly + 1))
		return VariantStep(Variant(vBranch, inGame.copy(moves = vVariantMoves), vKept), vMoves.size)
	}

	/**
	 * Bilan des coups déjà analysés de la variante (partie tronquée à la dernière position analysée), ou
	 * null si aucun coup ne l'est encore.
	 */
	fun review(inVariant: Variant, inReviewer: GameReviewer): GameReview? {
		val vCount = inVariant.analysis.size - 1
		if (vCount < 1) return null
		return inReviewer.review(inVariant.game.copy(moves = inVariant.game.moves.take(vCount)), inVariant.analysis)
	}
}
