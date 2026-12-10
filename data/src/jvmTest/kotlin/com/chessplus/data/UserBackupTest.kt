package com.chessplus.data

import com.chessplus.analysis.engine.EngineLine
import com.chessplus.analysis.engine.Score
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.review.MoveReview
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.core.model.Theme
import com.chessplus.core.model.ThemeSet
import com.chessplus.core.puzzle.PuzzleResult
import com.chessplus.core.rating.Glicko2RatingSystem
import com.chessplus.core.rules.kStandardFen
import com.chessplus.data.analysis.AnalysisRepository
import com.chessplus.data.user.ProgressRepository
import com.chessplus.data.user.UserBackup
import com.chessplus.data.user.UserDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests de l'export et de la vérification d'une sauvegarde de la progression.
 */
class UserBackupTest {
	/** Vérifie qu'une base exportée est valide et contient la progression, et qu'un autre fichier est refusé. */
	@Test
	fun exportAndValidate() = runBlocking<Unit> {
		val vDirectory = Files.createTempDirectory("chessplus-backup").toFile()
		try {
			val vSource = createUserDatabase(File(vDirectory, "user.db"))
			val vRepository = ProgressRepository(vSource, Glicko2RatingSystem())
			vRepository.recordResult(TestDatabases.puzzle("p1", 1500, ThemeSet.of(Theme.Fork)), PuzzleResult.Success, 0, 0, inRated = true, inNow = 1_000L)
			// Partie analysée et erreur retrouvée : la sauvegarde couvre aussi les tables de l'analyse.
			val vGame = Game(7, "", Player("A", null, null), Player("B", null, null), "*", null, null, null, null, kStandardFen, GameReplay.replay(kStandardFen, listOf("e2e4")))
			val vAnalysis = listOf(
				PositionAnalysis(0, Score.Centipawns(30), "e2e4", listOf(EngineLine(1, 20, Score.Centipawns(30), listOf("e2e4")))),
				PositionAnalysis(1, Score.Centipawns(30), "e7e5", listOf(EngineLine(1, 20, Score.Centipawns(30), listOf("e7e5")))),
			)
			val vAnalyses = AnalysisRepository(vSource)
			vAnalyses.save(vGame, vAnalysis, GameReview(listOf(MoveReview(0, MoveClass.Best, 0.0, 100.0, "e2e4")), 100.0, null, emptyList(), null), 2_000L)
			vAnalyses.markSolved(7, 0, 3_000L)
			val vExport = File(vDirectory, "export.db")
			UserBackup.export(vSource, vExport.absolutePath)
			vSource.close()
			assertEquals(UserDatabase.kVersion, UserBackup.validate(vExport.absolutePath))
			val vRestored = createUserDatabase(vExport)
			try {
				assertEquals(listOf("p1"), vRestored.userDao().observeAllAttempts().first().map { it.puzzleId })
				assertEquals(1, vRestored.userDao().countSuccessesSince(0L))
				val vRestoredGame = AnalysisRepository(vRestored).load(7)!!
				assertEquals(vGame, vRestoredGame.game)
				assertEquals(setOf(0), vRestoredGame.solved)
			} finally {
				vRestored.close()
			}
			val vText = File(vDirectory, "notes.txt").apply { writeText("pas une base") }
			assertNull(UserBackup.validate(vText.absolutePath), "un fichier texte est refusé")
			val vPuzzles = createPuzzleDatabase(File(vDirectory, "puzzles.db"))
			vPuzzles.puzzleDao().count()
			vPuzzles.close()
			assertNull(UserBackup.validate(File(vDirectory, "puzzles.db").absolutePath), "la base des puzzles est refusée")
		} finally {
			vDirectory.deleteRecursively()
		}
	}
}
