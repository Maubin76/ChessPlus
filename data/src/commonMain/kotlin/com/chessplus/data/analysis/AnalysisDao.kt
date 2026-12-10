package com.chessplus.data.analysis

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Accès aux parties analysées et aux erreurs retrouvées (base utilisateur v6).
 */
@Dao
interface AnalysisDao {
	/**
	 * Crée ou remplace une partie analysée.
	 */
	@Upsert
	suspend fun upsertGame(inGame: AnalyzedGameEntity)

	/**
	 * Enregistre les analyses des positions d'une partie.
	 */
	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun insertPositions(inPositions: List<AnalyzedPositionEntity>)

	/**
	 * Retourne une partie analysée, ou null.
	 */
	@Query("SELECT * FROM analyzed_game WHERE id = :inGameId")
	suspend fun getGame(inGameId: Long): AnalyzedGameEntity?

	/**
	 * Retourne les analyses des positions d'une partie, dans l'ordre.
	 */
	@Query("SELECT * FROM analyzed_position WHERE gameId = :inGameId ORDER BY ply")
	suspend fun getPositions(inGameId: Long): List<AnalyzedPositionEntity>

	/**
	 * Observe les parties analysées, les plus récentes d'abord.
	 */
	@Query("SELECT * FROM analyzed_game ORDER BY analyzedAt DESC, id DESC")
	fun observeGames(): Flow<List<AnalyzedGameEntity>>

	/**
	 * Retourne les parties analysées, les plus récentes d'abord.
	 */
	@Query("SELECT * FROM analyzed_game ORDER BY analyzedAt DESC, id DESC")
	suspend fun getGames(): List<AnalyzedGameEntity>

	/**
	 * Retourne les positions atteintes par un coup des classifications données (gaffes, erreurs,
	 * occasions manquées), dans l'ordre des parties et des coups.
	 */
	@Query("SELECT * FROM analyzed_position WHERE moveClass IN (:inClasses) ORDER BY gameId, ply")
	suspend fun getPositionsOfClasses(inClasses: List<String>): List<AnalyzedPositionEntity>

	/**
	 * Retourne toutes les erreurs retrouvées.
	 */
	@Query("SELECT * FROM retry_solved")
	suspend fun getSolved(): List<RetrySolvedEntity>

	/**
	 * Retourne les parties au-delà des [inKeep] plus récentes.
	 */
	@Query("SELECT id FROM analyzed_game ORDER BY analyzedAt DESC, id DESC LIMIT -1 OFFSET :inKeep")
	suspend fun getGameIdsBeyond(inKeep: Int): List<Long>

	/**
	 * Supprime des parties analysées.
	 */
	@Query("DELETE FROM analyzed_game WHERE id IN (:inGameIds)")
	suspend fun deleteGames(inGameIds: List<Long>)

	/**
	 * Supprime les analyses des positions de parties.
	 */
	@Query("DELETE FROM analyzed_position WHERE gameId IN (:inGameIds)")
	suspend fun deletePositions(inGameIds: List<Long>)

	/**
	 * Supprime les erreurs retrouvées de parties.
	 */
	@Query("DELETE FROM retry_solved WHERE gameId IN (:inGameIds)")
	suspend fun deleteSolved(inGameIds: List<Long>)

	/**
	 * Note une erreur retrouvée (sans effet si elle l'est déjà).
	 */
	@Insert(onConflict = OnConflictStrategy.IGNORE)
	suspend fun insertSolved(inSolved: RetrySolvedEntity)

	/**
	 * Retourne les coups fautifs retrouvés d'une partie.
	 */
	@Query("SELECT moveIndex FROM retry_solved WHERE gameId = :inGameId")
	suspend fun getSolvedMoves(inGameId: Long): List<Int>

	/**
	 * Observe toutes les erreurs retrouvées.
	 */
	@Query("SELECT * FROM retry_solved")
	fun observeSolved(): Flow<List<RetrySolvedEntity>>
}
