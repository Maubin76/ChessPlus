package com.chessplus.analysis.review

import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay

/**
 * Variante affichée sous le commentaire d'un coup.
 */
enum class CommentLine {
	/** Meilleure suite depuis la position avant un coup imparfait. */
	Best,

	/** Suite prévue par le moteur après un bon coup. */
	Expected,
}

/**
 * Commentaire d'un coup, affiché sous l'échiquier. L'application en compose la phrase
 * (« Nf3 est une gaffe ») avec ses textes.
 *
 * @property san coup commenté, en notation algébrique.
 * @property moveClass classification du coup.
 * @property bestMove meilleur coup en notation algébrique, si le coup joué ne l'était pas, ou null.
 * @property lineKind nature de la variante, ou null sans variante.
 * @property line variante du moteur numérotée (« 12. Nf3 Nc6 13. Bb5 »), ou null.
 */
data class MoveComment(
	val san: String,
	val moveClass: MoveClass,
	val bestMove: String?,
	val lineKind: CommentLine?,
	val line: String?,
)

/**
 * Rédaction des commentaires de coups (repris d'AnalyzePlus).
 */
object MoveComments {
	/** Nombre maximal de demi-coups d'une variante affichée. */
	private const val kLineLength = 8

	/** Classifications pour lesquelles le coup joué est (au moins) aussi bon que celui du moteur. */
	private val kTopClasses = setOf(MoveClass.Brilliant, MoveClass.Great, MoveClass.Best, MoveClass.Book)

	/**
	 * Commentaire du coup qui mène à une position.
	 *
	 * @param inGame partie.
	 * @param inAnalysis analyse des positions (départ, puis après chaque coup).
	 * @param inReview bilan de la partie.
	 * @param inPly nombre de demi-coups joués (le coup commenté est le dernier).
	 * @return le commentaire, ou null pour la position de départ.
	 */
	fun of(inGame: Game, inAnalysis: List<PositionAnalysis>, inReview: GameReview, inPly: Int): MoveComment? {
		if (inPly < 1) return null
		val vMove = inGame.moves[inPly - 1]
		val vReview = inReview.moves[inPly - 1]
		val vFenBefore = if (inPly == 1) inGame.initialFen else inGame.moves[inPly - 2].fenAfter
		if (vReview.moveClass !in kTopClasses) {
			// Coup imparfait : meilleur coup et meilleure suite, depuis la position avant le coup.
			val vBestLine = inAnalysis.getOrNull(inPly - 1)?.lines?.firstOrNull()?.pv.orEmpty()
			val vSans = GameReplay.sanLine(vFenBefore, vBestLine, kLineLength)
			return MoveComment(vMove.san, vReview.moveClass, vSans.firstOrNull(), CommentLine.Best, numbered(vFenBefore, vSans).ifEmpty { null })
		}
		// Bon coup : suite prévue par le moteur depuis la position obtenue.
		val vNextLine = inAnalysis.getOrNull(inPly)?.lines?.firstOrNull()?.pv.orEmpty()
		val vSans = GameReplay.sanLine(vMove.fenAfter, vNextLine, kLineLength)
		return MoveComment(vMove.san, vReview.moveClass, null, if (vSans.isEmpty()) null else CommentLine.Expected, numbered(vMove.fenAfter, vSans).ifEmpty { null })
	}

	/**
	 * Numérote une suite de coups (« 12. Nf3 Nc6 13. Bb5 » ou « 12… Nc6 13. Bb5 », comme la notation de ChessPlus).
	 *
	 * @param inFen position de départ de la suite.
	 * @param inSans coups en notation algébrique.
	 * @return la suite numérotée.
	 */
	fun numbered(inFen: String, inSans: List<String>): String {
		val vFields = inFen.split(' ')
		var vNumber = vFields.getOrNull(5)?.toIntOrNull() ?: 1
		var vWhite = vFields.getOrNull(1) != "b"
		val vText = StringBuilder()
		inSans.forEachIndexed { vIndex, vSan ->
			if (vWhite) {
				vText.append("$vNumber. ")
			} else if (vIndex == 0) {
				vText.append("$vNumber… ")
			}
			vText.append(vSan).append(' ')
			if (!vWhite) vNumber++
			vWhite = !vWhite
		}
		return vText.toString().trim()
	}
}
