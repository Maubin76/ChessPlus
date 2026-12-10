package com.chessplus.analysis.review

import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.whiteToMove
import kotlin.math.max

/**
 * Classification d'un coup, du meilleur au pire, sur le modèle de l'analyse de partie de Chess.com.
 */
enum class MoveClass {
	/** Sacrifice de matériel correct, trouvé alors que la partie n'était pas déjà gagnée. */
	Brilliant,

	/** Seul bon coup d'une position critique. */
	Great,

	/** Meilleur coup selon le moteur. */
	Best,

	/** Presque aussi bon que le meilleur coup. */
	Excellent,

	/** Coup correct, sans être le meilleur. */
	Good,

	/** Coup de la théorie des ouvertures. */
	Book,

	/** Perte légère. */
	Inaccuracy,

	/** Perte nette. */
	Mistake,

	/** Occasion manquée : l'erreur de l'adversaire n'est pas exploitée. */
	Miss,

	/** Faute grave. */
	Blunder,
}

/**
 * Bilan d'un coup.
 *
 * @property moveIndex indice du coup dans la partie.
 * @property moveClass classification.
 * @property expectedPointsLost points attendus perdus par le coup (0 à 1).
 * @property accuracy précision du coup (0 à 100).
 * @property bestMove meilleur coup selon le moteur, en notation UCI, ou null.
 */
data class MoveReview(val moveIndex: Int, val moveClass: MoveClass, val expectedPointsLost: Double, val accuracy: Double, val bestMove: String?)

/**
 * Bilan d'une partie.
 *
 * @property moves bilan de chaque coup.
 * @property whiteAccuracy précision des blancs, ou null sans coup.
 * @property blackAccuracy précision des noirs, ou null sans coup.
 * @property whiteWinPercents pourcentage de gain des blancs dans chaque position (départ, puis après chaque coup).
 * @property opening ouverture jouée (la plus avancée de la théorie), ou null.
 */
data class GameReview(
	val moves: List<MoveReview>,
	val whiteAccuracy: Double?,
	val blackAccuracy: Double?,
	val whiteWinPercents: List<Double>,
	val opening: Opening?,
) {
	/**
	 * Nombre de coups de chaque classification pour un joueur.
	 *
	 * @param inWhite vrai pour les blancs.
	 * @param inGame partie analysée.
	 * @return le nombre de coups par classification (toutes présentes, éventuellement à 0).
	 */
	fun counts(inWhite: Boolean, inGame: Game): Map<MoveClass, Int> {
		val vCounts = MoveClass.entries.associateWith { 0 }.toMutableMap()
		moves.filter { inGame.moves[it.moveIndex].isWhite == inWhite }.forEach { vCounts[it.moveClass] = vCounts.getValue(it.moveClass) + 1 }
		return vCounts
	}
}

/**
 * Classe les coups d'une partie analysée et calcule la précision des joueurs.
 *
 * Seuils de points attendus perdus publiés par Chess.com : meilleur 0, excellent jusqu'à 0,02,
 * bon jusqu'à 0,05, imprécision jusqu'à 0,10, erreur jusqu'à 0,20, gaffe au-delà.
 *
 * @property book livre d'ouvertures, ou null pour ne pas reconnaître la théorie.
 * @property material détection des sacrifices, reprises et échecs (chesslib sur Android et la JVM).
 */
class GameReviewer(private val book: OpeningBook?, private val material: MaterialRules = defaultMaterialRules()) {
	companion object {
		/** Perte maximale d'un coup excellent. */
		private const val kExcellentMax = 0.02

		/** Perte maximale d'un bon coup. */
		private const val kGoodMax = 0.05

		/** Perte maximale d'une imprécision. */
		private const val kInaccuracyMax = 0.10

		/** Perte maximale d'une erreur. */
		private const val kMistakeMax = 0.20

		/** Écart minimal avec le deuxième meilleur coup pour un « seul bon coup ». */
		private const val kGreatGap = 0.20

		/** Au-delà, sans le coup joué, la partie était déjà gagnée : pas de coup brillant. */
		private const val kAlreadyWinning = 0.95

		/** En deçà, après le coup, la position est mauvaise : pas de coup brillant. */
		private const val kBrilliantMinAfter = 0.45
	}

	/**
	 * Établit le bilan d'une partie.
	 *
	 * @param inGame partie.
	 * @param inAnalysis analyse de chaque position (départ, puis après chaque coup).
	 * @return le bilan.
	 */
	fun review(inGame: Game, inAnalysis: List<PositionAnalysis>): GameReview {
		require(inAnalysis.size == inGame.moves.size + 1) { "Analyse incomplète" }
		val vFens = listOf(inGame.initialFen) + inGame.moves.map { it.fenAfter }
		val vWhiteWinPercents = inAnalysis.map { WinChances.winPercent(it.score) }
		val vReviews = ArrayList<MoveReview>(inGame.moves.size)
		var vInBook = book != null
		var vOpening: Opening? = null
		for ((vIndex, vMove) in inGame.moves.withIndex()) {
			val vBefore = inAnalysis[vIndex]
			val vWhite = whiteToMove(vFens[vIndex])
			// Points attendus du joueur avec le meilleur coup, puis avec le coup joué.
			val vBestPoints = WinChances.expectedPoints(vBefore.score.forSide(vWhite))
			val vPlayedLine = vBefore.lines.firstOrNull { it.pv.firstOrNull() == vMove.uci }
			val vPlayedScore = vPlayedLine?.score ?: inAnalysis[vIndex + 1].score
			val vPlayedPoints = if (vMove.uci == vBefore.bestMove) vBestPoints else WinChances.expectedPoints(vPlayedScore.forSide(vWhite))
			val vLoss = max(0.0, vBestPoints - vPlayedPoints)
			val vAccuracy = Accuracy.ofMove(vBestPoints * 100, vPlayedPoints * 100)

			vInBook = vInBook && book!!.contains(vMove.fenAfter)
			if (vInBook) book!!.opening(vMove.fenAfter)?.let { vOpening = it }
			val vClass = when {
				vInBook -> MoveClass.Book
				else -> classify(inGame, vFens, inAnalysis, vReviews, vIndex, vWhite, vBestPoints, vPlayedPoints, vLoss)
			}
			vReviews.add(MoveReview(vIndex, vClass, vLoss, vAccuracy, vBefore.bestMove))
		}
		val (vWhiteAccuracy, vBlackAccuracy) = Accuracy.ofGame(vWhiteWinPercents, whiteToMove(inGame.initialFen))
		return GameReview(vReviews, vWhiteAccuracy, vBlackAccuracy, vWhiteWinPercents, vOpening)
	}

	/**
	 * Classe un coup hors théorie.
	 *
	 * @param inGame partie.
	 * @param inFens positions de la partie (départ, puis après chaque coup).
	 * @param inAnalysis analyse de chaque position.
	 * @param inPrevious bilans des coups précédents.
	 * @param inIndex indice du coup.
	 * @param inWhite vrai si le coup est joué par les blancs.
	 * @param inBestPoints points attendus du joueur avec le meilleur coup.
	 * @param inPlayedPoints points attendus du joueur avec le coup joué.
	 * @param inLoss points attendus perdus.
	 * @return la classification.
	 */
	private fun classify(
		inGame: Game,
		inFens: List<String>,
		inAnalysis: List<PositionAnalysis>,
		inPrevious: List<MoveReview>,
		inIndex: Int,
		inWhite: Boolean,
		inBestPoints: Double,
		inPlayedPoints: Double,
		inLoss: Double,
	): MoveClass {
		val vMove = inGame.moves[inIndex]
		val vBefore = inAnalysis[inIndex]
		// Deuxième meilleur coup : celui qui n'est pas joué parmi les deux lignes du moteur.
		val vAlternative = vBefore.lines.firstOrNull { it.pv.firstOrNull() != vMove.uci }
		val vAlternativePoints = vAlternative?.let { WinChances.expectedPoints(it.score.forSide(inWhite)) }

		if (inLoss <= kExcellentMax && vAlternativePoints != null &&
			vAlternativePoints < kAlreadyWinning && inPlayedPoints >= kBrilliantMinAfter &&
			material.isSacrifice(inFens[inIndex], vMove.uci, vMove.fenAfter)
		) {
			return MoveClass.Brilliant
		}
		val vIsBest = vMove.uci == vBefore.bestMove || inLoss == 0.0
		if (vIsBest && vAlternativePoints != null && inPlayedPoints - vAlternativePoints >= kGreatGap) {
			// Une reprise ou une parade à un échec est presque forcée : pas de quoi la saluer.
			val vPreviousUci = inGame.moves.getOrNull(inIndex - 1)?.uci
			if (!material.isRecapture(vPreviousUci, inFens.getOrNull(inIndex - 1), vMove.uci) && !material.isInCheck(inFens[inIndex])) {
				return MoveClass.Great
			}
		}
		if (vIsBest) return MoveClass.Best
		if (inLoss <= kExcellentMax) return MoveClass.Excellent
		if (inLoss <= kGoodMax) return MoveClass.Good
		// Occasion manquée : l'adversaire vient de se tromper, le coup laisse passer l'avantage
		// sans pour autant rendre la position du joueur pire qu'avant l'erreur adverse.
		val vOpponentMistake = inPrevious.lastOrNull()?.takeIf { it.moveClass == MoveClass.Mistake || it.moveClass == MoveClass.Blunder }
		if (vOpponentMistake != null && inLoss > kInaccuracyMax && inIndex >= 1) {
			val vPointsBeforeMistake = WinChances.expectedPoints(inAnalysis[inIndex - 1].score.forSide(inWhite))
			if (inPlayedPoints >= vPointsBeforeMistake - kExcellentMax) return MoveClass.Miss
		}
		return when {
			inLoss <= kInaccuracyMax -> MoveClass.Inaccuracy
			inLoss <= kMistakeMax -> MoveClass.Mistake
			else -> MoveClass.Blunder
		}
	}
}

/**
 * Évaluation vue par un camp, à partir d'une évaluation du point de vue des blancs.
 *
 * @param inWhite vrai pour les blancs.
 * @return l'évaluation du point de vue de ce camp.
 */
fun Score.forSide(inWhite: Boolean): Score = if (inWhite) this else flip()
