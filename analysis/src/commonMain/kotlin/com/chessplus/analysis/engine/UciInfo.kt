package com.chessplus.analysis.engine

/**
 * Ligne « info » du protocole UCI portant une évaluation.
 *
 * @property depth profondeur.
 * @property rank rang de la ligne (MultiPV), 1 si absent.
 * @property score évaluation, du point de vue du camp au trait.
 * @property bound vrai si l'évaluation n'est qu'une borne (« lowerbound », « upperbound »).
 * @property pv suite de coups prévue (vide en fin de partie).
 */
data class UciInfo(val depth: Int, val rank: Int, val score: Score, val bound: Boolean, val pv: List<String>) {
	companion object {
		/**
		 * Lit une ligne envoyée par le moteur.
		 *
		 * Exemple : `info depth 12 seldepth 19 multipv 1 score cp -28 wdl 41 922 37 nodes 58491 pv e7e5 g1f3`.
		 *
		 * @param inLine ligne reçue.
		 * @return l'évaluation, ou null si la ligne n'en porte pas.
		 */
		fun parse(inLine: String): UciInfo? {
			val vTokens = inLine.trim().split(Regex("\\s+"))
			if (vTokens.firstOrNull() != "info") return null
			var vDepth: Int? = null
			var vRank = 1
			var vScore: Score? = null
			var vBound = false
			var vPv = emptyList<String>()
			var vIndex = 1
			while (vIndex < vTokens.size) {
				when (vTokens[vIndex]) {
					"depth" -> vDepth = vTokens.getOrNull(++vIndex)?.toIntOrNull()
					"multipv" -> vRank = vTokens.getOrNull(++vIndex)?.toIntOrNull() ?: 1
					"score" -> {
						val vKind = vTokens.getOrNull(++vIndex)
						val vValue = vTokens.getOrNull(++vIndex)?.toIntOrNull() ?: return null
						vScore = when (vKind) {
							"cp" -> Score.Centipawns(vValue)
							// « mate 0 » : le camp au trait est mat ; « mate -n » : il est mat en n coups.
							"mate" -> Score.Mate(kotlin.math.abs(vValue), vValue > 0)
							else -> return null
						}
					}
					"lowerbound", "upperbound" -> vBound = true
					// La suite de coups est toujours le dernier champ de la ligne.
					"pv" -> {
						vPv = vTokens.subList(vIndex + 1, vTokens.size)
						vIndex = vTokens.size
					}
					// Champs à valeur unique ignorés (nodes, nps, time...), sauf « string » qui occupe toute la ligne.
					"string" -> return null
					"wdl" -> vIndex += 3
					else -> vIndex++
				}
				vIndex++
			}
			val vFinalDepth = vDepth ?: return null
			val vFinalScore = vScore ?: return null
			return UciInfo(vFinalDepth, vRank, vFinalScore, vBound, vPv)
		}
	}
}
