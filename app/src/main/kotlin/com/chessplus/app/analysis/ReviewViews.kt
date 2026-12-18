package com.chessplus.app.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.review.CommentLine
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.MoveComment
import com.chessplus.analysis.review.RatingEstimate
import com.chessplus.app.R
import com.chessplus.app.ui.components.formatRating
import com.chessplus.app.ui.theme.ChessPlusTheme

/*
 * Vues du bilan d'une partie analysée, reprises d'AnalyzePlus : pastilles de classification,
 * commentaire du coup, précisions, graphique d'évaluation, décompte des classifications, coups.
 */

/** Classifications marquées d'un repère sur le graphique d'évaluation. */
private val kMarkedClasses = setOf(MoveClass.Brilliant, MoveClass.Great, MoveClass.Mistake, MoveClass.Miss, MoveClass.Blunder)

/**
 * Symbole d'une classification : annotation d'échecs (« !! », « ?! ») ou icône pleine dessinée.
 *
 * @property label libellé (ressource).
 * @property symbol annotation écrite sur la pastille, ou null si elle porte une icône.
 * @property icon icône de la pastille, ou null si elle porte une annotation.
 */
data class MoveClassStyle(val label: Int, val symbol: String?, val icon: Int?)

/**
 * Retourne le libellé et le symbole d'une classification.
 */
fun MoveClass.style(): MoveClassStyle = when (this) {
	MoveClass.Brilliant -> MoveClassStyle(R.string.class_brilliant, "!!", null)
	MoveClass.Great -> MoveClassStyle(R.string.class_great, "!", null)
	MoveClass.Best -> MoveClassStyle(R.string.class_best, null, R.drawable.ic_badge_star)
	MoveClass.Excellent -> MoveClassStyle(R.string.class_excellent, null, R.drawable.ic_badge_check)
	MoveClass.Good -> MoveClassStyle(R.string.class_good, null, R.drawable.ic_badge_check)
	MoveClass.Book -> MoveClassStyle(R.string.class_book, null, R.drawable.ic_badge_book)
	MoveClass.Inaccuracy -> MoveClassStyle(R.string.class_inaccuracy, "?!", null)
	MoveClass.Mistake -> MoveClassStyle(R.string.class_mistake, "?", null)
	MoveClass.Miss -> MoveClassStyle(R.string.class_miss, null, R.drawable.ic_badge_cross)
	MoveClass.Blunder -> MoveClassStyle(R.string.class_blunder, "??", null)
}

/**
 * Pastille carrée d'une classification (coins `radiusXs` : pas de formes rondes dans le design
 * system), annotation en mono ou icône pleine.
 *
 * @param inClass classification.
 * @param inSize côté de la pastille.
 * @param inMuted vrai pour une pastille atténuée (classification absente de la partie).
 */
@Composable
fun MoveClassBadge(inClass: MoveClass, inSize: Dp = 18.dp, inMuted: Boolean = false) {
	val vStyle = inClass.style()
	val vInk = if (inMuted) ChessPlusTheme.colors.lineStrong else ChessPlusTheme.moveClasses.badgeInk
	Box(
		Modifier
			.size(inSize)
			.clip(RoundedCornerShape(ChessPlusTheme.radius.radiusXs))
			.background(if (inMuted) ChessPlusTheme.colors.surfaceSunken else ChessPlusTheme.moveClasses[inClass]),
		contentAlignment = Alignment.Center,
	) {
		if (vStyle.icon != null) {
			Icon(painterResource(vStyle.icon), contentDescription = stringResource(vStyle.label), tint = vInk, modifier = Modifier.size(inSize * 0.62f))
		} else {
			val vFontSize = (inSize.value * if (vStyle.symbol.orEmpty().length > 1) 0.5f else 0.6f).sp
			Text(
				vStyle.symbol.orEmpty(),
				style = ChessPlusTheme.typography.moves.copy(fontWeight = FontWeight(600), fontSize = vFontSize, lineHeight = vFontSize, letterSpacing = (-0.5).sp),
				color = vInk,
				textAlign = TextAlign.Center,
			)
		}
	}
}

/**
 * Commentaire du coup affiché, dans la carte de retour de ChessPlus : filet de la couleur de la
 * classification, verdict de la même couleur, coup joué, meilleur coup et variante ; touchable si
 * [inOnClick] est donné (jouer la suite).
 */
@Composable
fun CommentCard(inComment: MoveComment, inOnClick: (() -> Unit)? = null) {
	val vColors = ChessPlusTheme.colors
	val vClassColor = ChessPlusTheme.moveClasses[inComment.moveClass]
	val vShape = RoundedCornerShape(ChessPlusTheme.radius.radiusMd)
	Column(
		Modifier
			.fillMaxWidth()
			.clip(vShape)
			.background(vColors.surfaceRaised)
			.border(1.dp, vClassColor, vShape)
			.then(if (inOnClick != null) Modifier.clickable(onClick = inOnClick) else Modifier)
			.padding(horizontal = 12.dp, vertical = 10.dp),
		verticalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space1),
	) {
		Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ChessPlusTheme.spacing.space2)) {
			MoveClassBadge(inComment.moveClass, 20.dp)
			Text(stringResource(R.string.analysis_verdict, stringResource(inComment.moveClass.style().label)), style = ChessPlusTheme.typography.button.copy(lineHeight = 20.sp), color = vClassColor, maxLines = 1)
			Text(inComment.san, style = ChessPlusTheme.typography.moves, color = vColors.ink, maxLines = 1)
			inComment.bestMove?.let {
				Text(stringResource(R.string.analysis_best), style = ChessPlusTheme.typography.small, color = vColors.inkMuted, maxLines = 1, modifier = Modifier.padding(start = ChessPlusTheme.spacing.space1))
				Text(it, style = ChessPlusTheme.typography.moves, color = vColors.accent, maxLines = 1)
			}
		}
		val vLine = inComment.line
		val vKind = inComment.lineKind
		if (vLine != null && vKind != null) {
			// Intitulé en Inter, variante en mono, dans un seul texte qui se coupe naturellement.
			val vSmall = ChessPlusTheme.typography.small
			val vMoves = ChessPlusTheme.typography.movesSmall
			val vLabel = stringResource(if (vKind == CommentLine.Best) R.string.analysis_line_best else R.string.analysis_line_expected)
			Text(
				buildAnnotatedString {
					withStyle(SpanStyle(fontFamily = vSmall.fontFamily, fontSize = vSmall.fontSize)) { append(vLabel) }
					append("  ")
					withStyle(SpanStyle(fontFamily = vMoves.fontFamily, fontSize = vMoves.fontSize, fontWeight = vMoves.fontWeight)) { append(vLine) }
				},
				style = vSmall,
				color = vColors.inkMuted,
				maxLines = 2,
				overflow = TextOverflow.Ellipsis,
			)
		}
	}
}

/**
 * Petit carré du camp d'un joueur, comme le « Trait aux blancs » de ChessPlus.
 */
@Composable
fun SideSquare(inWhite: Boolean, inSize: Dp = 10.dp) {
	val vColors = ChessPlusTheme.colors
	val vShape = RoundedCornerShape(2.dp)
	Box(Modifier.size(inSize).clip(vShape).background(if (inWhite) vColors.pieceWhite else vColors.pieceBlack).border(1.dp, vColors.lineStrong, vShape))
}

/**
 * Précision des deux joueurs : deux tuiles séparées par un filet (grille de chiffres de ChessPlus),
 * avec le classement estimé sur la partie sous la précision ([RatingEstimate], ancré sur le classement Chess.com).
 */
@Composable
fun AccuracyTiles(inGame: Game, inReview: GameReview) {
	val vColors = ChessPlusTheme.colors
	val vShape = RoundedCornerShape(ChessPlusTheme.radius.radiusMd)
	Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(vShape).background(vColors.line).border(1.dp, vColors.line, vShape), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
		for ((vPlayer, vAccuracy, vWhite) in listOf(Triple(inGame.white, inReview.whiteAccuracy, true), Triple(inGame.black, inReview.blackAccuracy, false))) {
			Column(Modifier.weight(1f).fillMaxHeight().background(vColors.surfaceRaised).padding(horizontal = 14.dp, vertical = ChessPlusTheme.spacing.space3)) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					SideSquare(vWhite)
					Text(vPlayer.name, style = ChessPlusTheme.typography.small, color = vColors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
				}
				Text(vAccuracy?.let(::formatAccuracy) ?: "–", style = ChessPlusTheme.typography.stat, color = vColors.ink, maxLines = 1)
				RatingEstimate.estimate(vPlayer.rating, vAccuracy)?.let { vEstimate ->
					Text(stringResource(R.string.analysis_estimated_rating), style = ChessPlusTheme.typography.small, color = vColors.inkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
					Text(formatRating(vEstimate), style = ChessPlusTheme.typography.moves, color = vColors.ink, maxLines = 1)
				}
			}
		}
	}
}

/**
 * Graphique d'évaluation : part des blancs en `pieceWhite` sur fond `pieceBlack`, comme la barre
 * d'évaluation ; repères carrés sur les coups marquants, trait `accent` sur la position affichée.
 * Toucher le graphique va au coup correspondant.
 */
@Composable
fun EvalGraph(inReview: GameReview, inSelectedPly: Int, inOnSelectPly: (Int) -> Unit) {
	val vColors = ChessPlusTheme.colors
	val vClassColors = ChessPlusTheme.moveClasses
	val vPercents = inReview.whiteWinPercents
	val vShape = RoundedCornerShape(ChessPlusTheme.radius.radiusMd)
	Box(Modifier.fillMaxWidth().height(88.dp).clip(vShape).border(1.dp, vColors.line, vShape)) {
		Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
			drawRect(vColors.pieceBlack)
			if (vPercents.size < 2) return@Canvas
			val vStep = size.width / (vPercents.size - 1)
			val vPoint = { inIndex: Int -> Offset(inIndex * vStep, size.height * (1 - vPercents[inIndex].toFloat() / 100)) }
			val vArea = Path().apply {
				moveTo(0f, size.height)
				vPercents.indices.forEach { lineTo(vPoint(it).x, vPoint(it).y) }
				lineTo(size.width, size.height)
				close()
			}
			drawPath(vArea, vColors.pieceWhite)
			drawLine(vColors.lineStrong.copy(alpha = 0.5f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1.dp.toPx())
			// Position affichée.
			val vX = inSelectedPly.coerceIn(0, vPercents.lastIndex) * vStep
			drawLine(vColors.accent, Offset(vX, 0f), Offset(vX, size.height), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Butt)
			val vMark = 6.dp.toPx()
			inReview.moves.filter { it.moveClass in kMarkedClasses }.forEach { vMove ->
				val vCenter = vPoint(vMove.moveIndex + 1)
				val vTopLeft = Offset((vCenter.x - vMark / 2).coerceIn(0f, size.width - vMark), (vCenter.y - vMark / 2).coerceIn(0f, size.height - vMark))
				drawRect(vClassColors[vMove.moveClass], vTopLeft, Size(vMark, vMark))
				drawRect(vColors.surfaceRaised, vTopLeft, Size(vMark, vMark), style = Stroke(1.dp.toPx()))
			}
		}
		// Zones tactiles : une colonne par position, pour aller au coup touché.
		Row(Modifier.fillMaxWidth().fillMaxHeight()) {
			vPercents.indices.forEach { vPly ->
				Box(Modifier.weight(1f).fillMaxHeight().clickable { inOnSelectPly(vPly) })
			}
		}
	}
}

/**
 * Nombre de coups de chaque classification pour les deux joueurs : pastille et libellé au centre,
 * compteurs en mono de chaque côté (classifications absentes atténuées).
 */
@Composable
fun ClassCounts(inGame: Game, inReview: GameReview) {
	val vColors = ChessPlusTheme.colors
	val vWhite = inReview.counts(true, inGame)
	val vBlack = inReview.counts(false, inGame)
	val vShape = RoundedCornerShape(ChessPlusTheme.radius.radiusMd)
	Column(Modifier.fillMaxWidth().clip(vShape).background(vColors.surfaceRaised).border(1.dp, vColors.line, vShape).padding(vertical = ChessPlusTheme.spacing.space1)) {
		MoveClass.entries.forEach { vClass ->
			val vWhiteCount = vWhite.getValue(vClass)
			val vBlackCount = vBlack.getValue(vClass)
			val vEmpty = vWhiteCount == 0 && vBlackCount == 0
			Row(Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(horizontal = ChessPlusTheme.spacing.space4), verticalAlignment = Alignment.CenterVertically) {
				CountText(vWhiteCount, vClass, Modifier.width(40.dp), TextAlign.Start)
				Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
					MoveClassBadge(vClass, inMuted = vEmpty)
					Text(stringResource(vClass.style().label), style = ChessPlusTheme.typography.small, color = if (vEmpty) vColors.inkMuted else vColors.ink, modifier = Modifier.width(110.dp), maxLines = 1)
				}
				CountText(vBlackCount, vClass, Modifier.width(40.dp), TextAlign.End)
			}
		}
	}
}

/**
 * Compteur d'une classification : en couleur de la classification s'il est non nul.
 */
@Composable
private fun CountText(inCount: Int, inClass: MoveClass, inModifier: Modifier, inAlign: TextAlign) {
	Text(
		"$inCount",
		style = ChessPlusTheme.typography.moves.copy(fontWeight = FontWeight(if (inCount > 0) 600 else 500)),
		color = if (inCount > 0) ChessPlusTheme.moveClasses[inClass] else ChessPlusTheme.colors.lineStrong,
		textAlign = inAlign,
		modifier = inModifier,
	)
}

/**
 * Coup de la liste : pastille, coup en mono et évaluation de la position obtenue ; le coup affiché
 * est sur `accentSoft`, en `accent`.
 *
 * @param inSan coup en notation algébrique (vide pour une case vide).
 * @param inClass classification, ou null si la partie n'est pas encore classée.
 * @param inEval évaluation affichée, ou null.
 * @param inSelected vrai pour le coup affiché.
 * @param inOnClick action au toucher, ou null pour une case vide.
 * @param inModifier mise en page.
 */
@Composable
fun MoveCell(inSan: String, inClass: MoveClass?, inEval: String?, inSelected: Boolean, inOnClick: (() -> Unit)?, inModifier: Modifier = Modifier) {
	val vColors = ChessPlusTheme.colors
	Row(
		inModifier
			.heightIn(min = 36.dp)
			.clip(RoundedCornerShape(ChessPlusTheme.radius.radiusSm))
			.background(if (inSelected) vColors.accentSoft else vColors.surfaceRaised)
			.then(if (inOnClick != null) Modifier.clickable(onClick = inOnClick) else Modifier)
			.padding(horizontal = 6.dp),
		verticalAlignment = Alignment.CenterVertically,
		horizontalArrangement = Arrangement.spacedBy(6.dp),
	) {
		Box(Modifier.size(16.dp)) { inClass?.let { MoveClassBadge(it, 16.dp) } }
		Text(
			inSan,
			style = ChessPlusTheme.typography.moves.copy(fontWeight = FontWeight(if (inSelected) 600 else 500)),
			color = if (inSelected) vColors.accent else vColors.ink,
			maxLines = 1,
			modifier = Modifier.weight(1f),
		)
		inEval?.let { Text(it, style = ChessPlusTheme.typography.movesSmall, color = vColors.inkMuted, maxLines = 1) }
	}
}
