package com.chessplus.analysis.chesscom

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Lecture tolérante des champs JSON de Chess.com, sur le modèle des accesseurs « opt » d'org.json
 * qu'utilisait AnalyzePlus : un champ absent ou nul donne la valeur par défaut.
 */

/**
 * Retourne la valeur primitive d'un champ, ou null s'il est absent, nul ou composé.
 */
private fun JsonObject.primitive(inKey: String): JsonPrimitive? = (this[inKey] as? JsonPrimitive)?.takeIf { it !is JsonNull }

/**
 * Retourne un champ texte (un nombre ou un booléen est rendu sous forme de texte).
 */
internal fun JsonObject.text(inKey: String, inDefault: String = ""): String = primitive(inKey)?.content ?: inDefault

/**
 * Retourne un champ entier.
 */
internal fun JsonObject.integer(inKey: String, inDefault: Int = 0): Int = primitive(inKey)?.intOrNull ?: inDefault

/**
 * Retourne un champ entier long.
 */
internal fun JsonObject.long(inKey: String, inDefault: Long = 0L): Long = primitive(inKey)?.longOrNull ?: inDefault

/**
 * Retourne un champ booléen.
 */
internal fun JsonObject.boolean(inKey: String, inDefault: Boolean): Boolean = primitive(inKey)?.booleanOrNull ?: inDefault

/**
 * Retourne un objet imbriqué, ou null.
 */
internal fun JsonObject.child(inKey: String): JsonObject? = this[inKey] as? JsonObject

/**
 * Retourne un objet imbriqué obligatoire.
 *
 * @throws IllegalArgumentException s'il manque.
 */
internal fun JsonObject.requireChild(inKey: String): JsonObject = child(inKey) ?: throw IllegalArgumentException("Champ « $inKey » absent")

/**
 * Retourne un tableau, ou null.
 */
internal fun JsonObject.array(inKey: String): JsonArray? = this[inKey] as? JsonArray

/**
 * Retourne l'élément comme objet, ou null.
 */
internal fun JsonElement.asObject(): JsonObject? = this as? JsonObject
