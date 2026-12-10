package com.chessplus.core.chesscom

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Tests de l'extraction de la référence d'une partie.
 */
class GameReferenceTest {
	/**
	 * Un identifiant seul donne une partie de type inconnu.
	 */
	@Test
	fun idOnly() {
		assertEquals(GameReference(189134040280, null), GameReference.parse(" 189134040280 "))
	}

	/**
	 * Les différentes formes de liens sont reconnues, avec leur type.
	 */
	@Test
	fun links() {
		assertEquals(GameReference(189134040280, GameKind.Live), GameReference.parse("https://www.chess.com/game/live/189134040280"))
		assertEquals(GameReference(123456, GameKind.Daily), GameReference.parse("https://www.chess.com/game/daily/123456"))
		assertEquals(GameReference(123456, GameKind.Live), GameReference.parse("https://www.chess.com/live/game/123456"))
		assertEquals(GameReference(123456, GameKind.Daily), GameReference.parse("chess.com/daily/game/123456"))
		assertEquals(GameReference(123456, GameKind.Live), GameReference.parse("https://www.chess.com/analysis/game/live/123456?tab=review"))
		assertEquals(GameReference(123456, GameKind.Live), GameReference.parse("https://www.chess.com/fr/game/live/123456"))
		assertEquals(GameReference(123456, null), GameReference.parse("https://www.chess.com/game/123456"))
	}

	/**
	 * Un lien au milieu d'un texte partagé est reconnu.
	 */
	@Test
	fun sharedText() {
		assertEquals(
			GameReference(189134040280, GameKind.Live),
			GameReference.parse("Regarde ma partie : https://www.chess.com/game/live/189134040280?username=Hikaru"),
		)
	}

	/**
	 * Un texte sans partie est refusé.
	 */
	@Test
	fun invalid() {
		assertNull(GameReference.parse(""))
		assertNull(GameReference.parse("https://www.chess.com/member/hikaru"))
		assertNull(GameReference.parse("12"))
	}
}
