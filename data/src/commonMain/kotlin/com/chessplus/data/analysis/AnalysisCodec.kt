package com.chessplus.data.analysis

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score

/**
 * Codage texte des lignes du moteur dans la base : une ligne par entrée, séparées par « ; »,
 * chacune « rang,profondeur,évaluation,coups » (coups UCI séparés par des espaces). Évaluation :
 * « c35 » (centièmes de pion), « mw3 » (mat donné en 3), « ml0 » (mat subi).
 */
object AnalysisCodec {
	/** Séparateur des lignes. */
	private const val kLineSeparator = ";"

	/** Séparateur des champs d'une ligne. */
	private const val kFieldSeparator = ","

	/**
	 * Code des lignes du moteur, chacune tronquée à [inMaxPvLength] coups.
	 */
	fun encodeLines(inLines: List<EngineLine>, inMaxPvLength: Int): String = inLines.joinToString(kLineSeparator) { vLine ->
		listOf(vLine.rank.toString(), vLine.depth.toString(), encodeScore(vLine.score), vLine.pv.take(inMaxPvLength).joinToString(" ")).joinToString(kFieldSeparator)
	}

	/**
	 * Décode des lignes codées par [encodeLines].
	 *
	 * @throws IllegalArgumentException si le texte est mal formé.
	 */
	fun decodeLines(inText: String): List<EngineLine> {
		if (inText.isEmpty()) return emptyList()
		return inText.split(kLineSeparator).map { vText ->
			val vFields = vText.split(kFieldSeparator)
			require(vFields.size == 4) { "Ligne du moteur mal formée : $vText" }
			EngineLine(vFields[0].toInt(), vFields[1].toInt(), decodeScore(vFields[2]), vFields[3].split(' ').filter { it.isNotEmpty() })
		}
	}

	/**
	 * Code une évaluation.
	 */
	fun encodeScore(inScore: Score): String = when (inScore) {
		is Score.Centipawns -> "c${inScore.value}"
		is Score.Mate -> "m${if (inScore.winning) "w" else "l"}${inScore.moves}"
	}

	/**
	 * Décode une évaluation codée par [encodeScore].
	 *
	 * @throws IllegalArgumentException si le texte est mal formé.
	 */
	fun decodeScore(inText: String): Score = when {
		inText.startsWith("c") -> Score.Centipawns(inText.substring(1).toInt())
		inText.startsWith("mw") -> Score.Mate(inText.substring(2).toInt(), true)
		inText.startsWith("ml") -> Score.Mate(inText.substring(2).toInt(), false)
		else -> throw IllegalArgumentException("Évaluation mal formée : $inText")
	}
}
