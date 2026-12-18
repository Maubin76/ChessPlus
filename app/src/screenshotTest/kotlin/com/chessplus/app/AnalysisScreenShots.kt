package com.chessplus.app

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.chessplus.analysis.chesscom.ArchiveGame
import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.AnalysisPass
import com.chessplus.analysis.review.GameReviewer
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.app.analysis.AnalysisActions
import com.chessplus.app.analysis.AnalysisContent
import com.chessplus.app.analysis.AnalysisHomeActions
import com.chessplus.app.analysis.AnalysisPanel
import com.chessplus.app.analysis.AnalysisHomeContent
import com.chessplus.app.analysis.AnalysisHomeUiState
import com.chessplus.app.analysis.AnalysisQueueState
import com.chessplus.app.analysis.AnalysisUiState
import com.chessplus.app.analysis.QueueProgress
import com.chessplus.app.analysis.Variant
import com.chessplus.app.analysis.Variants
import com.chessplus.app.ui.theme.ChessPlusTheme
import com.chessplus.core.model.Square
import com.chessplus.core.rules.kStandardFen
import com.chessplus.data.analysis.AnalyzedGameSummary

/** Heure de référence des captures : 10 décembre 2026, 18 h. */
private const val kNow = 1797012000000L

/** Partie de l'Opéra (Morphy contre le duc de Brunswick et le comte Isouard, Paris, 1858). */
private val kOperaMoves = (
	"e2e4 e7e5 g1f3 d7d6 d2d4 c8g4 d4e5 g4f3 d1f3 d6e5 f1c4 g8f6 f3b3 d8e7 b1c3 c7c6 c1g5 b7b5 c3b5 c6b5 " +
		"c4b5 b8d7 e1c1 a8d8 d1d7 d8d7 h1d1 e7e6 b5d7 f6d7 b3b8 d7b8 d1d8"
	).split(' ')

/** Évaluations des blancs après chaque demi-coup (centièmes de pion), la dernière étant le mat. */
private val kOperaScores = listOf(
	30, 30, 30, 45, 40, 110, 110, 130, 130, 140, 140, 160, 160, 190, 190, 210, 210, 330, 330, 420,
	420, 450, 450, 470, 470, 900, 900, 950, 950, 1100, 1100, 1300, 1300,
)

/** Meilleure suite après 3. d4, à la place de 3… Fg4 (imprécision). */
private val kBetterLine = listOf("e5d4", "f3d4", "g8f6", "b1c3", "f8e7")

/** Partie de l'Opéra, avec des pendules fictives. */
private val kOpera = Game(
	1858, "https://www.chess.com/game/live/1858", Player("Morphy", 2690, "GM"), Player("Duke Karl", 1850, null), "1-0",
	null, "1858.11.02", "180+2", "C41", kStandardFen,
	GameReplay.replay(kStandardFen, kOperaMoves, List(kOperaMoves.size) { 1800 - it * 25 }),
)

/** Analyse de chaque position de la partie de l'Opéra : le coup joué en tête, une alternative un peu moins bonne. */
private val kOperaAnalysis: List<PositionAnalysis> = (0..kOperaMoves.size).map { vPly ->
	if (vPly == kOperaMoves.size) {
		PositionAnalysis(vPly, Score.Mate(0, true), null, listOf(EngineLine(1, 20, Score.Mate(0, true), emptyList())))
	} else {
		val vWhite = vPly % 2 == 0
		val vScore = if (vPly == 0) 30 else kOperaScores[vPly - 1]
		val vBest = if (vPly == 5) kBetterLine else listOf(kOperaMoves[vPly])
		val vAlternative = if (vPly == 5) listOf(kOperaMoves[vPly]) else listOf("a2a3")
		val vNext = if (vPly == 5) 40 else kOperaScores[vPly]
		val vWorse = if (vWhite) vNext - 25 else vNext + 25
		PositionAnalysis(vPly, Score.Centipawns(vNext), vBest.first(), listOf(EngineLine(1, 20, Score.Centipawns(vNext), vBest), EngineLine(2, 20, Score.Centipawns(if (vPly == 5) 110 else vWorse), vAlternative)))
			.copy(score = Score.Centipawns(vScore))
	}
}

/** Bilan de la partie de l'Opéra (sans livre d'ouvertures). */
private val kOperaReview = GameReviewer(null).review(kOpera, kOperaAnalysis)

/** Actions sans effet des captures de l'analyse. */
private val kAnalysisActions = AnalysisActions({}, {}, {}, {}, {})

/** Actions sans effet des captures de l'onglet Analyse. */
private val kHomeActions = AnalysisHomeActions({}, {}, {}, {}, {}, {}, {})

/** Dernières parties fictives du joueur « Morphy ». */
private val kRecent = listOf(
	ArchiveGame(1L, "https://www.chess.com/game/live/1", Player("Duke Karl", 1218, null), Player("Morphy", 1240, null), "0-1", (kNow - 12 * 60_000) / 1000, "180+2", "blitz", "", kStandardFen, ""),
	ArchiveGame(2L, "https://www.chess.com/game/live/2", Player("Morphy", 1236, null), Player("Anderssen_58", 1302, null), "0-1", (kNow - 47 * 60_000) / 1000, "180+2", "blitz", "", kStandardFen, ""),
	ArchiveGame(3L, "https://www.chess.com/game/live/3", Player("Paulsen", 1190, null), Player("Morphy", 1229, null), "1/2-1/2", (kNow - 3 * 3_600_000) / 1000, "600", "rapid", "", kStandardFen, ""),
	ArchiveGame(4L, "https://www.chess.com/game/daily/4", Player("Morphy", 1225, null), Player("Harrwitz", 1275, null), "1-0", (kNow - 26 * 3_600_000) / 1000, "1/86400", "daily", "", kStandardFen, ""),
)

/** Parties déjà analysées : la première des dernières parties et deux plus anciennes. */
private val kAnalyzed = listOf(
	AnalyzedGameSummary(1L, "https://www.chess.com/game/live/1", Player("Duke Karl", 1218, null), Player("Morphy", 1240, null), "0-1", "2026.12.10", "180+2", kNow, 81.3, 92.4),
	AnalyzedGameSummary(1858L, "https://www.chess.com/game/live/1858", Player("Morphy", 2690, "GM"), Player("Duke Karl", 1850, null), "1-0", "1858.11.02", "180+2", kNow - 86_400_000, 100.0, 89.8),
	AnalyzedGameSummary(1859L, "https://www.chess.com/game/live/1859", Player("Löwenthal", 2500, null), Player("Morphy", 2690, null), "1/2-1/2", "1858.07.19", "600", kNow - 2 * 86_400_000, 84.0, 88.1),
)

/** Onglet Analyse : dernières parties (dont une analysée), autre partie, parties analysées. */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisHomeShot() = ChessPlusTheme {
	AnalysisHomeContent(AnalysisHomeUiState(username = "Morphy", recentGames = kRecent, analyzed = kAnalyzed), kNow, kHomeActions)
}

/** Onglet Analyse sans pseudo : la carte qui le demande, et une erreur de lien. */
@PreviewTest
@Preview(name = "Clair", device = kDevice, showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_NORMAL)
@Composable
fun AnalysisHomeEmptyShot() = ChessPlusTheme(inDarkTheme = false) {
	AnalysisHomeContent(
		AnalysisHomeUiState(input = "chess.com/member/hikaru", linkError = com.chessplus.app.analysis.AnalysisHomeError.InvalidLink),
		kNow,
		kHomeActions,
	)
}

/** Onglet Analyse pendant le chargement des dernières parties. */
@PreviewTest
@Preview(name = "Sombre", device = kDevice, showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
@Composable
fun AnalysisHomeLoadingShot() = ChessPlusTheme(inDarkTheme = true) {
	AnalysisHomeContent(AnalysisHomeUiState(username = "Morphy", recentLoading = true, analyzed = kAnalyzed.drop(1)), kNow, kHomeActions)
}

/** Onglet Analyse en grande police. */
@PreviewTest
@Preview(name = "Grande police", device = kDevice, showSystemUi = true, fontScale = 1.3f)
@Composable
fun AnalysisHomeLargeFontShot() = ChessPlusTheme(inDarkTheme = false) {
	AnalysisHomeContent(AnalysisHomeUiState(username = "Morphy", recentGames = kRecent, analyzed = kAnalyzed), kNow, kHomeActions)
}

/**
 * Variante de la partie de l'Opéra : 3. Bc4 au lieu de 3. d4, puis 3… Bg4 ?, qui permet 4. Nxe5 (piège de Légal).
 */
private val kOperaVariant: Variant = run {
	val vBranch = assertNotNullVariant(Variants.play(kOpera, kOperaAnalysis, null, 4, "f1c4").variant)
	val vAfterBishop = assertNotNullVariant(Variants.play(kOpera, kOperaAnalysis, vBranch, 5, "c8g4").variant)
	val vAnalysis = vAfterBishop.analysis + listOf(
		PositionAnalysis(5, Score.Centipawns(40), "g8f6", listOf(EngineLine(1, 20, Score.Centipawns(40), listOf("g8f6", "d2d3", "f8e7")), EngineLine(2, 20, Score.Centipawns(210), listOf("c8g4")))),
		PositionAnalysis(6, Score.Centipawns(210), "f3e5", listOf(EngineLine(1, 20, Score.Centipawns(210), listOf("f3e5", "d6e5", "d1g4")))),
	)
	val vVariant = vAfterBishop.copy(analysis = vAnalysis)
	vVariant.copy(review = Variants.review(vVariant, GameReviewer(null)))
}

/**
 * Variante attendue (capture) : échoue tout de suite si le coup ne crée pas de variante.
 */
private fun assertNotNullVariant(inVariant: Variant?): Variant = requireNotNull(inVariant) { "variante attendue" }

/** Variante explorée : 3… Bg4 ?, flèche verte du meilleur coup, flèche bleue de 4. Nxe5, carte « Variante ». */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisVariantShot() = ChessPlusTheme {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6, variant = kOperaVariant), true, kAnalysisActions)
}

/** Variante explorée en grande police, pièce sélectionnée (coups possibles). */
@PreviewTest
@Preview(name = "Grande police", device = kDevice, showSystemUi = true, fontScale = 1.3f)
@Composable
fun AnalysisVariantLargeFontShot() = ChessPlusTheme(inDarkTheme = false) {
	AnalysisContent(
		AnalysisUiState(
			kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6, variant = kOperaVariant,
			selected = Square.fromAlgebraic("f3"), targets = setOf("e5", "d4", "h4", "g5", "g1").map { Square.fromAlgebraic(it) }.toSet(),
		),
		true,
		kAnalysisActions,
	)
}

/** Volet Bilan ouvert, sur l'imprécision 3… Bg4. */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisReviewPanelShot() = ChessPlusTheme {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6), true, kAnalysisActions, AnalysisPanel.Review)
}

/** Volet Coups ouvert, sur l'imprécision 3… Bg4. */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisMovesPanelShot() = ChessPlusTheme {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6), true, kAnalysisActions, AnalysisPanel.Moves)
}

/** Volet Bilan en grande police. */
@PreviewTest
@Preview(name = "Grande police", device = kDevice, showSystemUi = true, fontScale = 1.3f)
@Composable
fun AnalysisReviewPanelLargeFontShot() = ChessPlusTheme(inDarkTheme = false) {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6), true, kAnalysisActions, AnalysisPanel.Review)
}

/** Partie fictive tirée d'une des dernières parties (sans coups : seuls les joueurs comptent dans la file). */
private fun queuedGame(inGame: ArchiveGame): Game = Game(inGame.id, inGame.url, inGame.white, inGame.black, inGame.result, null, null, inGame.timeControl, null, kStandardFen, emptyList())

/** File d'analyse : deuxième partie en cours d'affinage, deux en attente. */
private val kQueue = AnalysisQueueState(
	pending = listOf(queuedGame(kRecent[2]), queuedGame(kRecent[3])),
	current = QueueProgress(queuedGame(kRecent[1]), AnalysisPass.Refine, 18, 30, emptyList(), null),
	batchDone = 1,
	batchTotal = 4,
)

/** Onglet Analyse pendant l'analyse en arrière-plan : carte de la file, avancement et attente dans les lignes. */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisHomeQueueShot() = ChessPlusTheme {
	AnalysisHomeContent(AnalysisHomeUiState(username = "Morphy", recentGames = kRecent + kRecent[0].copy(id = 5L, endTime = (kNow - 50 * 3_600_000) / 1000), analyzed = kAnalyzed, queue = kQueue), kNow, kHomeActions)
}

/** Onglet Analyse pendant l'analyse en arrière-plan, en grande police. */
@PreviewTest
@Preview(name = "Grande police", device = kDevice, showSystemUi = true, fontScale = 1.3f)
@Composable
fun AnalysisHomeQueueLargeFontShot() = ChessPlusTheme(inDarkTheme = false) {
	AnalysisHomeContent(AnalysisHomeUiState(username = "Morphy", recentGames = kRecent, analyzed = kAnalyzed, queue = kQueue), kNow, kHomeActions)
}

/** Analyse terminée, sur l'imprécision 3… Fg4 : flèche du meilleur coup, pastille, commentaire. */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisInaccuracyShot() = ChessPlusTheme {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6), true, kAnalysisActions)
}

/** Analyse terminée, sur le mat final, avec le bilan visible. */
@PreviewTest
@DesignPreviews
@Composable
fun AnalysisMateShot() = ChessPlusTheme {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = kOperaMoves.size, flipped = true), true, kAnalysisActions)
}

/** Analyse en cours (12 positions sur 34). */
@PreviewTest
@Preview(name = "Clair", device = kDevice, showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_NORMAL)
@Composable
fun AnalysisRunningShot() = ChessPlusTheme(inDarkTheme = false) {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis.take(12), analyzing = true, selectedPly = 4), true, kAnalysisActions)
}

/** Affinage en cours : bilan provisoire de la passe rapide, progression de la passe normale. */
@PreviewTest
@Preview(name = "Sombre", device = kDevice, showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
@Composable
fun AnalysisRefiningShot() = ChessPlusTheme(inDarkTheme = true) {
	AnalysisContent(
		AnalysisUiState(
			kOpera, analysis = kOperaAnalysis, review = kOperaReview, analyzing = true, selectedPly = 0,
			pass = com.chessplus.analysis.review.AnalysisPass.Refine, refined = 9, refineTotal = 30, provisional = true,
		),
		true,
		kAnalysisActions,
	)
}

/** Analyse en grande police. */
@PreviewTest
@Preview(name = "Grande police", device = kDevice, showSystemUi = true, fontScale = 1.3f, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
@Composable
fun AnalysisLargeFontShot() = ChessPlusTheme(inDarkTheme = true) {
	AnalysisContent(AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = kOperaReview, selectedPly = 6), true, kAnalysisActions)
}

/** Analyse vue du côté du joueur des noirs : accès à « Réessayer tes erreurs », une erreur déjà retrouvée. */
@PreviewTest
@Preview(name = "Clair", device = kDevice, showSystemUi = true, uiMode = Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_NORMAL)
@Composable
fun AnalysisRetryShot() = ChessPlusTheme(inDarkTheme = false) {
	// Deux erreurs des noirs : 9… b5 (gaffe) et 11… Nbd7 (erreur), la première déjà retrouvée.
	val vReview = kOperaReview.copy(
		moves = kOperaReview.moves.map {
			when (it.moveIndex) {
				17 -> it.copy(moveClass = com.chessplus.analysis.review.MoveClass.Blunder)
				21 -> it.copy(moveClass = com.chessplus.analysis.review.MoveClass.Mistake)
				else -> it
			}
		},
	)
	AnalysisContent(
		AnalysisUiState(kOpera, analysis = kOperaAnalysis, review = vReview, selectedPly = 0, flipped = true, username = "Duke Karl", solved = setOf(17)),
		true,
		kAnalysisActions,
	)
}

