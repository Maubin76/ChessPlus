package com.chessplus.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.chessplus.analysis.review.MoveClass

/**
 * Couleurs des classifications de coups (analyse des parties), accordées à la palette de ChessPlus :
 * meilleur en vert `success`, erreur en orange de la série, gaffe en rouge `danger`. Reprises d'AnalyzePlus.
 *
 * @property fills couleur de fond de chaque classification (pastilles, filets, compteurs).
 * @property badgeInk couleur du symbole ou de l'icône posé sur une pastille.
 * @property reply flèche bleue de la meilleure réponse de l'adversaire après une imprécision, une erreur ou une gaffe.
 */
data class MoveClassColors(val fills: Map<MoveClass, Color>, val badgeInk: Color, val reply: Color) {
	/**
	 * Retourne la couleur d'une classification.
	 */
	operator fun get(inClass: MoveClass): Color = fills.getValue(inClass)
}

/** Classifications, thème clair : teintes assez foncées pour porter un symbole blanc. */
val kLightMoveClassColors = MoveClassColors(
	mapOf(
		MoveClass.Brilliant to Color(0xFF138A7A),
		MoveClass.Great to Color(0xFF3B6C99),
		MoveClass.Best to Color(0xFF2E7D4F),
		MoveClass.Excellent to Color(0xFF55893A),
		MoveClass.Good to Color(0xFF6C8873),
		MoveClass.Book to Color(0xFF8C6E45),
		MoveClass.Inaccuracy to Color(0xFFA47A07),
		MoveClass.Mistake to Color(0xFFD9600F),
		MoveClass.Miss to Color(0xFFC2493D),
		MoveClass.Blunder to Color(0xFFB3261E),
	),
	Color(0xFFFFFFFF),
	Color(0xFF1E6FD9),
)

/** Classifications, thème sombre : teintes claires qui portent un symbole foncé. */
val kDarkMoveClassColors = MoveClassColors(
	mapOf(
		MoveClass.Brilliant to Color(0xFF4CC9B4),
		MoveClass.Great to Color(0xFF82AED8),
		MoveClass.Best to Color(0xFF6CC98F),
		MoveClass.Excellent to Color(0xFF9CCB7C),
		MoveClass.Good to Color(0xFFA3BBA8),
		MoveClass.Book to Color(0xFFC9AA7C),
		MoveClass.Inaccuracy to Color(0xFFE6C352),
		MoveClass.Mistake to Color(0xFFF28A3C),
		MoveClass.Miss to Color(0xFFF0928A),
		MoveClass.Blunder to Color(0xFFF2675D),
	),
	Color(0xFF17181A),
	Color(0xFF5FA2F0),
)

/** Couleurs des classifications courantes, fournies par [ChessPlusTheme]. */
val kLocalMoveClassColors = staticCompositionLocalOf { kLightMoveClassColors }
