package com.chessplus.analysis.review

/**
 * Valeur du matériel et détection des sacrifices, pour reconnaître les coups brillants et les
 * reprises évidentes. Les positions sont données en FEN et les coups en notation UCI.
 */
interface MaterialRules {
	/**
	 * Indique si un coup sacrifie du matériel : après le coup, l'adversaire peut prendre une pièce
	 * (au moins un cavalier ou un fou) non défendue, ou défendue mais attaquée par une pièce de
	 * moindre valeur, et ce gain dépasse le matériel que le coup vient de prendre. La pièce doit
	 * être mise en prise par le coup lui-même : une pièce déjà en prise avant ne compte pas.
	 *
	 * @param inFenBefore position avant le coup.
	 * @param inUci coup joué.
	 * @param inFenAfter position après le coup.
	 * @return vrai si le coup met du matériel en prise.
	 */
	fun isSacrifice(inFenBefore: String, inUci: String, inFenAfter: String): Boolean

	/**
	 * Indique si un coup reprend sur la case où l'adversaire vient de prendre (reprise évidente).
	 *
	 * @param inPreviousUci coup précédent de l'adversaire, ou null.
	 * @param inFenBeforePrevious position avant le coup précédent, ou null.
	 * @param inUci coup joué.
	 * @return vrai si le coup est une reprise.
	 */
	fun isRecapture(inPreviousUci: String?, inFenBeforePrevious: String?, inUci: String): Boolean

	/**
	 * Indique si le camp au trait est en échec.
	 *
	 * @param inFen position.
	 * @return vrai si le roi du camp au trait est attaqué.
	 */
	fun isInCheck(inFen: String): Boolean
}

/**
 * Retourne l'implémentation de la plateforme (chesslib, source set `jvmShared`).
 */
expect fun defaultMaterialRules(): MaterialRules
