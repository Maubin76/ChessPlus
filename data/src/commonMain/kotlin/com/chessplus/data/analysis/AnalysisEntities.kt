package com.chessplus.data.analysis

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Partie Chess.com analysée, gardée pour être rouverte sans relancer le moteur (base utilisateur v6).
 * Les coups sont rejoués à la lecture pour retrouver leur notation et les positions.
 *
 * @property id identifiant Chess.com de la partie.
 * @property url lien de la partie sur Chess.com.
 * @property whiteName pseudo des blancs.
 * @property whiteRating classement des blancs au moment de la partie, ou null.
 * @property whiteTitle titre des blancs (« GM »...), ou null.
 * @property blackName pseudo des noirs.
 * @property blackRating classement des noirs au moment de la partie, ou null.
 * @property blackTitle titre des noirs, ou null.
 * @property result résultat (« 1-0 », « 0-1 », « 1/2-1/2 »).
 * @property termination fin de partie décrite par Chess.com, ou null.
 * @property date date de la partie (« 2026.12.09 »), ou null.
 * @property timeControl cadence (« 180+2 »), ou null.
 * @property eco code ECO de l'ouverture, ou null.
 * @property initialFen position de départ.
 * @property moves coups en notation UCI, séparés par des espaces.
 * @property clocks temps restant après chaque coup (dixièmes de seconde), séparés par des virgules, ou null.
 * @property analyzedAt date de l'analyse (millisecondes).
 * @property whiteAccuracy précision des blancs, ou null.
 * @property blackAccuracy précision des noirs, ou null.
 */
@Entity(
	tableName = "analyzed_game",
	indices = [Index("analyzedAt")],
)
data class AnalyzedGameEntity(
	@PrimaryKey val id: Long,
	val url: String,
	val whiteName: String,
	val whiteRating: Int?,
	val whiteTitle: String?,
	val blackName: String,
	val blackRating: Int?,
	val blackTitle: String?,
	val result: String,
	val termination: String?,
	val date: String?,
	val timeControl: String?,
	val eco: String?,
	val initialFen: String,
	val moves: String,
	val clocks: String?,
	val analyzedAt: Long,
	val whiteAccuracy: Double?,
	val blackAccuracy: Double?,
)

/**
 * Analyse d'une position d'une partie analysée.
 *
 * @property gameId identifiant de la partie.
 * @property ply nombre de demi-coups joués avant cette position (0 : position de départ).
 * @property bestMove meilleur coup en notation UCI, ou null si la partie est finie.
 * @property lines lignes du moteur, codées par [AnalysisCodec] (évaluations du point de vue des blancs).
 * @property moveClass classification du coup qui mène à cette position (nom de `MoveClass`), ou null au départ.
 */
@Entity(
	tableName = "analyzed_position",
	primaryKeys = ["gameId", "ply"],
)
data class AnalyzedPositionEntity(
	val gameId: Long,
	val ply: Int,
	val bestMove: String?,
	val lines: String,
	val moveClass: String?,
)

/**
 * Erreur retrouvée dans le mode « Mes erreurs » : elle sort de la liste des erreurs à rejouer.
 *
 * @property gameId identifiant de la partie.
 * @property moveIndex indice du coup fautif dans la partie.
 * @property solvedAt date à laquelle le bon coup a été trouvé (millisecondes).
 */
@Entity(
	tableName = "retry_solved",
	primaryKeys = ["gameId", "moveIndex"],
)
data class RetrySolvedEntity(
	val gameId: Long,
	val moveIndex: Int,
	val solvedAt: Long,
)
