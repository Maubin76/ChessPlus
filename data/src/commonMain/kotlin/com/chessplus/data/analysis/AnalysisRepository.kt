package com.chessplus.data.analysis

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.chessplus.analysis.game.Game
import com.chessplus.analysis.game.GameReplay
import com.chessplus.analysis.game.Player
import com.chessplus.analysis.review.GameReview
import com.chessplus.analysis.review.MoveClass
import com.chessplus.analysis.retry.Retry
import com.chessplus.analysis.review.PositionAnalysis
import com.chessplus.data.user.UserDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Partie analysée relue dans la base.
 *
 * @property game partie, coups rejoués.
 * @property analysis analyse de chaque position (départ, puis après chaque coup).
 * @property moveClasses classification de chaque coup (indice du coup), null si inconnue.
 * @property analyzedAt date de l'analyse (millisecondes).
 * @property whiteAccuracy précision des blancs, ou null.
 * @property blackAccuracy précision des noirs, ou null.
 * @property solved coups fautifs retrouvés dans le mode « Mes erreurs » (indices des coups).
 */
data class SavedAnalysis(
	val game: Game,
	val analysis: List<PositionAnalysis>,
	val moveClasses: List<MoveClass?>,
	val analyzedAt: Long,
	val whiteAccuracy: Double?,
	val blackAccuracy: Double?,
	val solved: Set<Int>,
)

/**
 * Résumé d'une partie analysée, pour la liste des parties analysées (sans les coups).
 *
 * @property id identifiant Chess.com.
 * @property url lien de la partie.
 * @property white joueur des blancs.
 * @property black joueur des noirs.
 * @property result résultat.
 * @property date date de la partie, ou null.
 * @property timeControl cadence, ou null.
 * @property analyzedAt date de l'analyse (millisecondes).
 * @property whiteAccuracy précision des blancs, ou null.
 * @property blackAccuracy précision des noirs, ou null.
 */
data class AnalyzedGameSummary(
	val id: Long,
	val url: String,
	val white: Player,
	val black: Player,
	val result: String,
	val date: String?,
	val timeControl: String?,
	val analyzedAt: Long,
	val whiteAccuracy: Double?,
	val blackAccuracy: Double?,
)

/**
 * Erreur du joueur à rejouer dans le mode « Mes erreurs ».
 *
 * @property gameId identifiant de la partie.
 * @property moveIndex indice du coup fautif dans la partie (au moins 1 : le coup précédent de
 *   l'adversaire ouvre le puzzle).
 * @property white vrai si le joueur a les blancs.
 */
data class MistakeRef(val gameId: Long, val moveIndex: Int, val white: Boolean)

/**
 * Enregistrement et lecture des parties analysées (remplace le fichier JSON d'AnalyzePlus) : au plus
 * [kMaxGames] parties, les plus récentes ; une partie analysée de nouveau remplace la précédente et
 * garde ses erreurs retrouvées.
 *
 * @property database base utilisateur.
 */
class AnalysisRepository(private val database: UserDatabase) {
	/** DAO des parties analysées. */
	private val dao: AnalysisDao = database.analysisDao()

	/**
	 * Enregistre une partie analysée et son bilan, puis supprime les parties au-delà des [kMaxGames]
	 * plus récentes, dans une seule transaction.
	 *
	 * @param inGame partie.
	 * @param inAnalysis analyse de chaque position (départ, puis après chaque coup).
	 * @param inReview bilan (classifications et précisions).
	 * @param inNow date de l'analyse (millisecondes).
	 */
	suspend fun save(inGame: Game, inAnalysis: List<PositionAnalysis>, inReview: GameReview, inNow: Long) {
		require(inAnalysis.size == inGame.moves.size + 1) { "Analyse incomplète" }
		val vClasses = inReview.moves.associate { it.moveIndex to it.moveClass }
		database.useWriterConnection { inTransactor ->
			inTransactor.immediateTransaction {
				dao.upsertGame(
					AnalyzedGameEntity(
						id = inGame.id,
						url = inGame.url,
						whiteName = inGame.white.name,
						whiteRating = inGame.white.rating,
						whiteTitle = inGame.white.title,
						blackName = inGame.black.name,
						blackRating = inGame.black.rating,
						blackTitle = inGame.black.title,
						result = inGame.result,
						termination = inGame.termination,
						date = inGame.date,
						timeControl = inGame.timeControl,
						eco = inGame.eco,
						initialFen = inGame.initialFen,
						moves = inGame.moves.joinToString(" ") { it.uci },
						clocks = inGame.moves.takeIf { vMoves -> vMoves.isNotEmpty() && vMoves.all { it.clockTenths != null } }?.joinToString(",") { it.clockTenths.toString() },
						analyzedAt = inNow,
						whiteAccuracy = inReview.whiteAccuracy,
						blackAccuracy = inReview.blackAccuracy,
					)
				)
				dao.deletePositions(listOf(inGame.id))
				dao.insertPositions(
					inAnalysis.map { vPosition ->
						AnalyzedPositionEntity(
							gameId = inGame.id,
							ply = vPosition.ply,
							bestMove = vPosition.bestMove,
							lines = AnalysisCodec.encodeLines(vPosition.lines, kMaxPvLength),
							moveClass = vClasses[vPosition.ply - 1]?.name,
						)
					}
				)
				val vOld = dao.getGameIdsBeyond(kMaxGames)
				if (vOld.isNotEmpty()) {
					dao.deletePositions(vOld)
					dao.deleteSolved(vOld)
					dao.deleteGames(vOld)
				}
			}
		}
	}

	/**
	 * Relit une partie analysée, coups rejoués, ou null si elle n'est pas gardée.
	 */
	suspend fun load(inGameId: Long): SavedAnalysis? {
		val vGame = dao.getGame(inGameId) ?: return null
		val vPositions = dao.getPositions(inGameId)
		val vMoves = vGame.moves.split(' ').filter { it.isNotEmpty() }
		val vClocks = vGame.clocks?.split(',')?.map { it.toInt() }.orEmpty()
		val vAnalysis = vPositions.map { vPosition ->
			val vLines = AnalysisCodec.decodeLines(vPosition.lines)
			PositionAnalysis(vPosition.ply, vLines.first().score, vPosition.bestMove, vLines)
		}
		return SavedAnalysis(
			game = Game(
				id = vGame.id,
				url = vGame.url,
				white = Player(vGame.whiteName, vGame.whiteRating, vGame.whiteTitle),
				black = Player(vGame.blackName, vGame.blackRating, vGame.blackTitle),
				result = vGame.result,
				termination = vGame.termination,
				date = vGame.date,
				timeControl = vGame.timeControl,
				eco = vGame.eco,
				initialFen = vGame.initialFen,
				moves = GameReplay.replay(vGame.initialFen, vMoves, vClocks),
			),
			analysis = vAnalysis,
			moveClasses = vPositions.drop(1).map { vPosition -> vPosition.moveClass?.let { vName -> MoveClass.entries.firstOrNull { it.name == vName } } },
			analyzedAt = vGame.analyzedAt,
			whiteAccuracy = vGame.whiteAccuracy,
			blackAccuracy = vGame.blackAccuracy,
			solved = dao.getSolvedMoves(inGameId).toSet(),
		)
	}

	/**
	 * Observe les parties analysées, les plus récentes d'abord.
	 */
	fun observeSummaries(): Flow<List<AnalyzedGameSummary>> = dao.observeGames().map { vGames ->
		vGames.map { vGame ->
			AnalyzedGameSummary(
				id = vGame.id,
				url = vGame.url,
				white = Player(vGame.whiteName, vGame.whiteRating, vGame.whiteTitle),
				black = Player(vGame.blackName, vGame.blackRating, vGame.blackTitle),
				result = vGame.result,
				date = vGame.date,
				timeControl = vGame.timeControl,
				analyzedAt = vGame.analyzedAt,
				whiteAccuracy = vGame.whiteAccuracy,
				blackAccuracy = vGame.blackAccuracy,
			)
		}
	}

	/**
	 * Retourne les erreurs pas encore retrouvées du joueur (gaffes, erreurs et occasions manquées), des
	 * parties les plus récentes aux plus anciennes et, dans une partie, dans l'ordre des coups.
	 *
	 * @param inUsername pseudo Chess.com du joueur : son camp dans chaque partie (les parties où il ne
	 *   joue pas sont ignorées).
	 * @param inGameId partie à laquelle se limiter, ou null pour toutes.
	 * @param inWhite camp du joueur dans la partie [inGameId], s'il est connu autrement que par le pseudo.
	 */
	suspend fun mistakeRefs(inUsername: String, inGameId: Long? = null, inWhite: Boolean? = null): List<MistakeRef> {
		val vName = inUsername.trim()
		val vSolved = dao.getSolved().map { it.gameId to it.moveIndex }.toSet()
		val vPositions = dao.getPositionsOfClasses(kRetryClasses.map { it.name }).groupBy { it.gameId }
		return dao.getGames().filter { inGameId == null || it.id == inGameId }.flatMap { vGame ->
			val vWhite = when {
				inGameId != null && inWhite != null -> inWhite
				vName.isNotEmpty() && vGame.whiteName.equals(vName, ignoreCase = true) -> true
				vName.isNotEmpty() && vGame.blackName.equals(vName, ignoreCase = true) -> false
				else -> return@flatMap emptyList()
			}
			val vWhiteStarts = vGame.initialFen.split(' ').getOrNull(1) != "b"
			vPositions[vGame.id].orEmpty().mapNotNull { vPosition ->
				val vIndex = vPosition.ply - 1
				val vMoverWhite = (vIndex % 2 == 0) == vWhiteStarts
				MistakeRef(vGame.id, vIndex, vWhite).takeIf { vIndex >= 1 && vMoverWhite == vWhite && (vGame.id to vIndex) !in vSolved }
			}
		}
	}

	/**
	 * Observe les erreurs retrouvées d'une partie (indices des coups fautifs).
	 */
	fun observeSolved(inGameId: Long): Flow<Set<Int>> = dao.observeSolved().map { vSolved -> vSolved.filter { it.gameId == inGameId }.map { it.moveIndex }.toSet() }

	/**
	 * Note qu'une erreur a été retrouvée dans le mode « Mes erreurs ».
	 *
	 * @param inGameId identifiant de la partie.
	 * @param inMoveIndex indice du coup fautif.
	 * @param inNow date (millisecondes).
	 */
	suspend fun markSolved(inGameId: Long, inMoveIndex: Int, inNow: Long) {
		dao.insertSolved(RetrySolvedEntity(inGameId, inMoveIndex, inNow))
	}

	companion object {
		/** Nombre maximal de parties analysées gardées. */
		const val kMaxGames = 50

		/** Nombre maximal de coups gardés par ligne du moteur (assez pour les variantes affichées). */
		const val kMaxPvLength = 8

		/** Classifications rejouées dans le mode « Mes erreurs ». */
		val kRetryClasses: Set<MoveClass> = Retry.kRetryClasses
	}
}
