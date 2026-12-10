package com.chessplus.app.ui.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessplus.app.ui.theme.ChessPlusTheme

/** Durée de l'animation de la barre (celle du glissement des pièces). */
private const val kEvalAnimationMs = 300

/**
 * Barre d'évaluation verticale de l'analyse (reprise d'AnalyzePlus) : part des blancs en `pieceWhite`,
 * des noirs en `pieceBlack`, le camp vu du bas en bas ; évaluation écrite en mono du côté du camp qui mène.
 *
 * @param inWhitePercent pourcentage de gain des blancs (0 à 100).
 * @param inLabel évaluation affichée (« 1,8 », « #3 »), vide pendant l'analyse.
 * @param inFlipped vrai si l'échiquier est retourné (blancs en haut).
 * @param inModifier mise en page (hauteur de l'échiquier).
 */
@Composable
fun EvalBar(inWhitePercent: Double, inLabel: String, inFlipped: Boolean, inModifier: Modifier = Modifier) {
	val vColors = ChessPlusTheme.colors
	val vMeasurer = rememberTextMeasurer()
	val vStyle = ChessPlusTheme.typography.coordinate.copy(fontSize = 8.sp, lineHeight = 8.sp)
	val vAnimated = remember { Animatable(inWhitePercent.toFloat()) }
	LaunchedEffect(inWhitePercent) { vAnimated.animateTo(inWhitePercent.toFloat(), tween(kEvalAnimationMs, easing = FastOutSlowInEasing)) }
	Canvas(inModifier.clip(RoundedCornerShape(ChessPlusTheme.radius.radiusXs))) {
		drawRect(vColors.pieceBlack)
		val vWhiteHeight = size.height * vAnimated.value / 100
		drawRect(vColors.pieceWhite, if (inFlipped) Offset.Zero else Offset(0f, size.height - vWhiteHeight), Size(size.width, vWhiteHeight))
		// Ligne d'égalité, discrète.
		drawLine(vColors.lineStrong.copy(alpha = 0.4f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1.dp.toPx())
		if (inLabel.isNotEmpty()) {
			val vWhiteAhead = vAnimated.value >= 50
			val vLayout = vMeasurer.measure(inLabel, vStyle.copy(color = if (vWhiteAhead) vColors.pieceBlack else vColors.pieceWhite))
			val vAtBottom = vWhiteAhead != inFlipped
			val vY = if (vAtBottom) size.height - vLayout.size.height - 4.dp.toPx() else 4.dp.toPx()
			drawText(vLayout, topLeft = Offset((size.width - vLayout.size.width) / 2, vY))
		}
	}
}
