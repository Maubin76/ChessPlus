package com.chessplus.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.chessplus.core.puzzle.PuzzleResult
import com.chessplus.data.analysis.RetrySolvedEntity
import com.chessplus.data.user.ChallengeRunEntity
import com.chessplus.data.user.DailyPuzzleEntity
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
 * Tests de la migration de la base utilisateur vers la dernière version : depuis la version 1 (v1.0
 * publiée) et depuis la version 5 (v2.0.0 publiée, avant l'analyse des parties), ce qui couvre aussi
 * l'import d'une sauvegarde de la progression faite avec ces versions.
 */
class UserMigrationTest {
	/**
	 * Retourne les requêtes de création du schéma exporté par Room, avec le vrai nom de chaque table
	 * à la place du paramètre `${TABLE_NAME}`.
	 */
	private fun createStatements(inSchema: String): List<String> {
		val vResult = mutableListOf<String>()
		var vTable = ""
		for (vMatch in Regex("\"(tableName|createSql)\": \"([^\"]+)\"").findAll(inSchema)) {
			if (vMatch.groupValues[1] == "tableName") {
				vTable = vMatch.groupValues[2]
			} else {
				vResult.add(vMatch.groupValues[2].replace("\${TABLE_NAME}", vTable))
			}
		}
		return vResult
	}

	/**
	 * Crée dans [inFile] une base utilisateur de la version [inVersion] exportée par Room, puis exécute [inInserts].
	 */
	private fun createVersion(inFile: File, inVersion: Int, inInserts: List<String>) {
		val vSchema = File("schemas/com.chessplus.data.user.UserDatabase/$inVersion.json").readText()
		val vIdentity = Regex("\"identityHash\": \"([0-9a-f]+)\"").find(vSchema)!!.groupValues[1]
		val vConnection = BundledSQLiteDriver().open(inFile.absolutePath)
		createStatements(vSchema).forEach { vConnection.execSQL(it) }
		vConnection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
		vConnection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$vIdentity')")
		inInserts.forEach { vConnection.execSQL(it) }
		vConnection.execSQL("PRAGMA user_version = $inVersion")
		vConnection.close()
	}

	/**
	 * Vérifie qu'une base de la version 5 (sauvegarde de la v2.0.0) passe en version 6 sans perte :
	 * progression, file de révision, puzzles du jour, et tables de l'analyse prêtes à l'emploi.
	 */
	@Test
	fun migrateFromVersion5() = runBlocking<Unit> {
		val vDirectory = Files.createTempDirectory("chessplus-migration5").toFile()
		val vFile = File(vDirectory, "user.db")
		try {
			createVersion(
				vFile, 5,
				listOf(
					"INSERT INTO attempt (puzzleId, playedAt, result, rated, puzzleRating, themesLow, themesHigh, mistakeCount, revealedCount, playerRatingBefore, playerRatingAfter, durationMs) " +
						"VALUES ('00sHx', 1000, 'Failure', 1, 1760, 0, 0, 1, 0, 1500.0, 1490.0, 12000)",
					"INSERT INTO puzzle_state (puzzleId, solved, attemptCount, failureCount, lastResult, lastPlayedAt) VALUES ('00sHx', 0, 1, 1, 'Failure', 1000)",
					"INSERT INTO review_item (puzzleId, level, dueAt, addedAt) VALUES ('00sHx', 1, 9000, 1000)",
					"INSERT INTO daily_puzzle (day, puzzleId, assignedAt) VALUES ('20261124', '00sHx', 900)",
				),
			)
			assertEquals(5, UserBackup.validate(vFile.absolutePath), "une sauvegarde de la v2.0.0 est acceptée à l'import")
			val vDatabase = createUserDatabase(vFile)
			try {
				assertEquals(listOf(12000L), vDatabase.userDao().observeAllAttempts().first().map { it.durationMs })
				assertEquals(1, vDatabase.userDao().getReviewItem("00sHx")?.level)
				assertEquals("00sHx", vDatabase.userDao().getDailyPuzzle("20261124")?.puzzleId)
				assertEquals(emptyList(), vDatabase.analysisDao().observeGames().first())
				vDatabase.analysisDao().insertSolved(RetrySolvedEntity(1L, 3, 2000L))
				assertEquals(listOf(3), vDatabase.analysisDao().getSolvedMoves(1L))
			} finally {
				vDatabase.close()
			}
			assertEquals(UserDatabase.kVersion, UserBackup.validate(vFile.absolutePath))
		} finally {
			vDirectory.deleteRecursively()
		}
	}

	/** Vérifie qu'une base de la version 1 garde ses tentatives et reçoit les nouvelles colonnes. */
	@Test
	fun migrateFromVersion1() = runBlocking<Unit> {
		val vDirectory = Files.createTempDirectory("chessplus-migration").toFile()
		val vFile = File(vDirectory, "user.db")
		try {
			val vSchema = File("schemas/com.chessplus.data.user.UserDatabase/1.json").readText()
			val vIdentity = Regex("\"identityHash\": \"([0-9a-f]+)\"").find(vSchema)!!.groupValues[1]
			val vConnection = BundledSQLiteDriver().open(vFile.absolutePath)
			createStatements(vSchema).forEach { vConnection.execSQL(it) }
			vConnection.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
			vConnection.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '$vIdentity')")
			vConnection.execSQL(
				"INSERT INTO attempt (puzzleId, playedAt, result, rated, puzzleRating, themesLow, themesHigh, mistakeCount, revealedCount, playerRatingBefore, playerRatingAfter) " +
					"VALUES ('00sHx', 1000, 'Success', 1, 1760, 0, 0, 0, 0, 1500.0, 1512.0)"
			)
			vConnection.execSQL("INSERT INTO puzzle_state (puzzleId, solved, attemptCount, failureCount, lastResult, lastPlayedAt) VALUES ('00sHx', 1, 1, 0, 'Success', 1000)")
			vConnection.execSQL("INSERT INTO puzzle_state (puzzleId, solved, attemptCount, failureCount, lastResult, lastPlayedAt) VALUES ('raté', 0, 1, 1, 'Failure', 5000)")
			vConnection.execSQL("PRAGMA user_version = 1")
			vConnection.close()

			val vDatabase = createUserDatabase(vFile)
			try {
				val vAttempts = vDatabase.userDao().observeAllAttempts().first()
				assertEquals(1, vAttempts.size)
				assertEquals("00sHx", vAttempts[0].puzzleId)
				assertEquals(PuzzleResult.Success, vAttempts[0].result)
				assertNull(vAttempts[0].durationMs)
				assertNull(vAttempts[0].failedAtMove)
				assertNull(vAttempts[0].playerDeviationAfter)
				vDatabase.userDao().insertChallengeRun(ChallengeRunEntity(kind = "rush", playedAt = 2000, score = 12, bestPuzzleRating = 1650, durationMs = 300_000))
				assertEquals(12, vDatabase.userDao().getBestChallengeScore("rush"))
				assertNull(vDatabase.userDao().getBestChallengeScore("survival"))
				vDatabase.userDao().insertDailyPuzzle(DailyPuzzleEntity("20261123", "00sHx", 3000))
				assertEquals(listOf("20261123"), vDatabase.userDao().getSolvedDailyDays(), "00sHx est réussi dans la base migrée")
				vDatabase.userDao().insertDailyPuzzle(DailyPuzzleEntity("20261123", "autre", 4000))
				assertEquals("00sHx", vDatabase.userDao().getDailyPuzzle("20261123")?.puzzleId, "un tirage existant n'est pas remplacé")
				assertEquals(5000L + 24L * 60 * 60 * 1000, vDatabase.userDao().getReviewItem("raté")?.dueAt, "un puzzle raté jamais réussi entre dans la révision")
				assertNull(vDatabase.userDao().getReviewItem("00sHx"), "un puzzle réussi n'y entre pas")
			} finally {
				vDatabase.close()
			}
		} finally {
			vDirectory.deleteRecursively()
		}
	}
}
