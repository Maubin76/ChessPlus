package com.chessplus.analysis.review

import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Précision d'une partie, calculée comme sur Lichess (formule publiée dans le code de lila) :
 * chaque coup reçoit une précision selon le pourcentage de gain perdu, puis la précision du joueur
 * est la moyenne d'une moyenne pondérée par la volatilité de la partie et d'une moyenne harmonique
 * (qui pénalise les grosses fautes). Seul écart avec Lichess : le plancher de la moyenne harmonique
 * ([kHarmonicFloor]), ajusté pour se rapprocher de Chess.com (formule non publiée, CAPS2).
 */
object Accuracy {
	/**
	 * Précision minimale d'un coup dans la moyenne harmonique. Lichess retient 1 : une seule gaffe
	 * catastrophique (d'une position gagnante à un mat subi) écrase alors toute la partie, alors que
	 * Chess.com reste indulgent. Calibré sur 50 parties passées au bilan sur Chess.com (2026-12-09) :
	 * à 10, l'écart moyen passe de 7,1 à 6,1 points vers 1200 (pire écart de 36 à 19), sans
	 * changement notable chez les joueurs forts (3,6 à 3,7).
	 */
	const val kHarmonicFloor = 10.0

	/**
	 * Précision d'un coup.
	 *
	 * @param inBefore pourcentage de gain du joueur avant son coup (avec le meilleur coup).
	 * @param inAfter pourcentage de gain du joueur après son coup.
	 * @return la précision, de 0 à 100.
	 */
	fun ofMove(inBefore: Double, inAfter: Double): Double {
		if (inAfter >= inBefore) return 100.0
		val vRaw = 103.1668100711649 * exp(-0.04354415386753951 * (inBefore - inAfter)) - 3.166924740191411
		// Bonus d'incertitude de Lichess : l'analyse du moteur n'est pas parfaite.
		return (vRaw + 1).coerceIn(0.0, 100.0)
	}

	/**
	 * Précision des deux joueurs.
	 *
	 * @param inWhiteWinPercents pourcentage de gain des blancs dans chaque position : départ, puis après chaque coup.
	 * @param inWhiteStarts vrai si les blancs jouent le premier coup.
	 * @param inHarmonicFloor précision minimale d'un coup dans la moyenne harmonique (1 chez Lichess).
	 * @return la précision des blancs et celle des noirs (de 0 à 100), ou null pour un joueur sans coup.
	 */
	fun ofGame(inWhiteWinPercents: List<Double>, inWhiteStarts: Boolean = true, inHarmonicFloor: Double = kHarmonicFloor): Pair<Double?, Double?> {
		val vMoveCount = inWhiteWinPercents.size - 1
		if (vMoveCount < 1) return null to null
		// Volatilité : écart type du pourcentage de gain sur une fenêtre glissante, une fenêtre par coup.
		val vWindowSize = (vMoveCount / 10).coerceIn(2, 8).coerceAtMost(inWhiteWinPercents.size)
		val vWindows = List((vWindowSize - 2).coerceAtLeast(0)) { inWhiteWinPercents.take(vWindowSize) } +
			inWhiteWinPercents.windowed(vWindowSize)
		val vWeights = vWindows.map { standardDeviation(it).coerceIn(0.5, 12.0) }
		val vWhite = ArrayList<Pair<Double, Double>>()
		val vBlack = ArrayList<Pair<Double, Double>>()
		for (vIndex in 0 until vMoveCount) {
			val vBefore = inWhiteWinPercents[vIndex]
			val vAfter = inWhiteWinPercents[vIndex + 1]
			val vWhiteMove = (vIndex % 2 == 0) == inWhiteStarts
			val vWeight = vWeights.getOrElse(vIndex) { vWeights.last() }
			if (vWhiteMove) {
				vWhite.add(ofMove(vBefore, vAfter) to vWeight)
			} else {
				vBlack.add(ofMove(100 - vBefore, 100 - vAfter) to vWeight)
			}
		}
		return ofPlayer(vWhite, inHarmonicFloor) to ofPlayer(vBlack, inHarmonicFloor)
	}

	/**
	 * Précision d'un joueur : moyenne de la moyenne pondérée et de la moyenne harmonique.
	 *
	 * @param inMoves précision et poids de chaque coup du joueur.
	 * @param inHarmonicFloor précision minimale d'un coup dans la moyenne harmonique.
	 * @return la précision, ou null sans coup.
	 */
	private fun ofPlayer(inMoves: List<Pair<Double, Double>>, inHarmonicFloor: Double): Double? {
		if (inMoves.isEmpty()) return null
		val vWeighted = inMoves.sumOf { it.first * it.second } / inMoves.sumOf { it.second }
		val vHarmonic = inMoves.size / inMoves.sumOf { 1 / it.first.coerceAtLeast(inHarmonicFloor) }
		return (vWeighted + vHarmonic) / 2
	}

	/**
	 * Écart type (de population) d'une série.
	 *
	 * @param inValues valeurs.
	 * @return l'écart type.
	 */
	private fun standardDeviation(inValues: List<Double>): Double {
		val vMean = inValues.average()
		return sqrt(inValues.sumOf { (it - vMean) * (it - vMean) } / inValues.size)
	}
}
