package com.chessplus.app.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Dernière release publiée de ChessPlus (API publique de GitHub, sans jeton). */
const val kLatestReleaseUrl = "https://api.github.com/repos/Maubin76/ChessPlus/releases/latest"

/** Agent demandé par l'API de GitHub. */
private const val kAgent = "ChessPlus"

/** Délai maximal de connexion et de la vérification (millisecondes). */
private const val kTimeoutMs = 5_000

/** Délai maximal entre deux paquets du téléchargement (millisecondes). */
private const val kReadMs = 30_000

/** Taille d'un paquet du téléchargement. */
private const val kBufferSize = 64 * 1024

/** Fin du nom de l'APK joint aux releases (ChessPlus-3.1.0.apk). */
private const val kApkSuffix = ".apk"

/** Lecteur de la réponse de GitHub. */
private val kJson = Json { ignoreUnknownKeys = true }

/**
 * Fichier joint à une release.
 *
 * @property name nom (ChessPlus-3.1.0.apk).
 * @property size taille en octets.
 * @property url adresse de téléchargement.
 * @property sha256 empreinte SHA-256 en hexadécimal donnée par GitHub, ou null si absente.
 */
data class ReleaseAsset(val name: String, val size: Long, val url: String, val sha256: String?)

/**
 * Release publiée sur GitHub.
 *
 * @property version numéro, sans le « v » du tag (3.1.0).
 * @property assets fichiers joints.
 */
data class Release(val version: String, val assets: List<ReleaseAsset>)

/**
 * Mise à jour à proposer.
 *
 * @property version version disponible.
 * @property current version installée.
 * @property asset APK à télécharger.
 */
data class UpdateOffer(val version: String, val current: String, val asset: ReleaseAsset)

/**
 * Lit la réponse de l'API de GitHub pour une release, ou retourne null si elle est illisible ou sans tag.
 */
fun parseRelease(inJson: String): Release? {
	val vRoot = runCatching { kJson.parseToJsonElement(inJson).jsonObject }.getOrNull() ?: return null
	val vTag = vRoot.text("tag_name")?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: return null
	val vAssets = runCatching { vRoot["assets"]?.jsonArray.orEmpty() }.getOrDefault(emptyList()).mapNotNull { vItem ->
		val vAsset = vItem as? JsonObject ?: return@mapNotNull null
		ReleaseAsset(
			name = vAsset.text("name") ?: return@mapNotNull null,
			size = runCatching { vAsset["size"]?.jsonPrimitive?.longOrNull }.getOrNull() ?: 0L,
			url = vAsset.text("browser_download_url") ?: return@mapNotNull null,
			sha256 = vAsset.text("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase(),
		)
	}
	return Release(vTag, vAssets)
}

/**
 * Texte d'un champ d'un objet JSON, ou null s'il est absent ou n'est pas un texte.
 */
private fun JsonObject.text(inKey: String): String? = runCatching { this[inKey]?.jsonPrimitive?.contentOrNull }.getOrNull()

/**
 * Indique si une version est plus récente qu'une autre, nombre par nombre (3.10 est plus récente que
 * 3.9 ; 3.0 et 3.0.0 sont égales). Un « v » en tête est accepté ; une partie non numérique compte pour 0.
 */
fun isNewer(inCandidate: String, inCurrent: String): Boolean {
	val vNew = versionParts(inCandidate)
	val vOld = versionParts(inCurrent)
	for (vIndex in 0 until maxOf(vNew.size, vOld.size)) {
		val vA = vNew.getOrElse(vIndex) { 0 }
		val vB = vOld.getOrElse(vIndex) { 0 }
		if (vA != vB) return vA > vB
	}
	return false
}

/**
 * Nombres d'une version (« v3.1.0 » → 3, 1, 0).
 */
private fun versionParts(inVersion: String): List<Int> = inVersion.trim().removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }

/**
 * Mise à jour à proposer, ou null : release pas plus récente, version ignorée par le joueur, ou pas d'APK joint.
 */
fun updateOffer(inRelease: Release, inCurrent: String, inIgnored: String = ""): UpdateOffer? {
	if (!isNewer(inRelease.version, inCurrent) || inRelease.version == inIgnored) return null
	val vAsset = inRelease.assets.firstOrNull { it.name.endsWith(kApkSuffix) } ?: return null
	return UpdateOffer(inRelease.version, inCurrent, vAsset)
}

/**
 * Source de la dernière release, remplaçable dans les tests.
 */
fun interface ReleaseSource {
	/**
	 * Retourne la dernière release, ou null si elle est introuvable ou illisible.
	 *
	 * @throws IOException si le service est injoignable.
	 */
	suspend fun latest(): Release?
}

/**
 * Dernière release du dépôt GitHub de ChessPlus. Seule l'adresse IP du téléphone est connue de
 * GitHub : rien d'autre n'est envoyé.
 *
 * @property url adresse de l'API (remplaçable pour les tests).
 */
class GitHubReleaseSource(private val url: String = kLatestReleaseUrl) : ReleaseSource {
	/**
	 * Interroge l'API de GitHub.
	 */
	override suspend fun latest(): Release? = withContext(Dispatchers.IO) {
		val vConnection = URL(url).openConnection() as HttpURLConnection
		try {
			vConnection.connectTimeout = kTimeoutMs
			vConnection.readTimeout = kTimeoutMs
			vConnection.setRequestProperty("User-Agent", kAgent)
			vConnection.setRequestProperty("Accept", "application/vnd.github+json")
			when (val vCode = vConnection.responseCode) {
				HttpURLConnection.HTTP_OK -> parseRelease(vConnection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
				HttpURLConnection.HTTP_NOT_FOUND -> null
				else -> throw IOException("réponse $vCode de GitHub")
			}
		} finally {
			vConnection.disconnect()
		}
	}
}

/**
 * Résultat d'une vérification.
 */
sealed interface UpdateCheck {
	/**
	 * Mise à jour disponible.
	 *
	 * @property offer mise à jour proposée.
	 */
	data class Available(val offer: UpdateOffer) : UpdateCheck

	/** Rien de plus récent (ou version ignorée). */
	data object UpToDate : UpdateCheck

	/** Service injoignable ou réponse illisible. */
	data object Unreachable : UpdateCheck
}

/**
 * Vérifie s'il existe une mise à jour, sans jamais lever d'exception.
 */
suspend fun checkUpdate(inSource: ReleaseSource, inCurrent: String, inIgnored: String = ""): UpdateCheck {
	val vRelease = try {
		inSource.latest()
	} catch (_: IOException) {
		null
	} ?: return UpdateCheck.Unreachable
	return updateOffer(vRelease, inCurrent, inIgnored)?.let { UpdateCheck.Available(it) } ?: UpdateCheck.UpToDate
}

/**
 * Télécharge l'APK d'une mise à jour et vérifie son empreinte. Le fichier est écrit à côté de la cible
 * puis renommé : la cible n'existe que complète et vérifiée. Annulable ; en cas d'échec ou
 * d'annulation, rien ne reste sur le disque.
 *
 * @param inAsset fichier à télécharger.
 * @param inTarget fichier de destination.
 * @param inOnProgress avancement, de 0 à 1.
 * @return le fichier téléchargé et vérifié.
 * @throws IOException si le téléchargement échoue, ou si le fichier est incomplet ou altéré.
 */
suspend fun downloadAsset(inAsset: ReleaseAsset, inTarget: File, inOnProgress: (Float) -> Unit = {}): File = withContext(Dispatchers.IO) {
	val vPart = File(inTarget.path + ".part")
	val vConnection = URL(inAsset.url).openConnection() as HttpURLConnection
	try {
		vConnection.connectTimeout = kTimeoutMs
		vConnection.readTimeout = kReadMs
		vConnection.setRequestProperty("User-Agent", kAgent)
		vConnection.setRequestProperty("Accept", "application/octet-stream")
		if (vConnection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("réponse ${vConnection.responseCode} au téléchargement")
		val vTotal = inAsset.size.takeIf { it > 0 } ?: vConnection.contentLengthLong
		val vDigest = MessageDigest.getInstance("SHA-256")
		var vRead = 0L
		inTarget.parentFile?.mkdirs()
		vConnection.inputStream.use { vInput ->
			vPart.outputStream().use { vOutput ->
				val vBuffer = ByteArray(kBufferSize)
				while (true) {
					currentCoroutineContext().ensureActive()
					val vCount = vInput.read(vBuffer)
					if (vCount < 0) break
					vOutput.write(vBuffer, 0, vCount)
					vDigest.update(vBuffer, 0, vCount)
					vRead += vCount
					if (vTotal > 0) inOnProgress((vRead.toFloat() / vTotal).coerceAtMost(1f))
				}
			}
		}
		val vHash = vDigest.digest().joinToString("") { "%02x".format(it) }
		if (inAsset.sha256 != null && vHash != inAsset.sha256) throw IOException("fichier altéré (empreinte différente)")
		if (inAsset.size > 0 && vRead != inAsset.size) throw IOException("fichier incomplet ($vRead octets sur ${inAsset.size})")
		inTarget.delete()
		if (!vPart.renameTo(inTarget)) throw IOException("impossible d'écrire ${inTarget.name}")
		inOnProgress(1f)
		inTarget
	} catch (vError: Throwable) {
		vPart.delete()
		throw vError
	} finally {
		vConnection.disconnect()
	}
}
