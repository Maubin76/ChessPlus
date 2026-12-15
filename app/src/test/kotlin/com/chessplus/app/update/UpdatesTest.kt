package com.chessplus.app.update

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests des mises à jour (repris de PatrimoinePlus) : versions, lecture de la release, offre,
 * vérification et téléchargement, sur un serveur HTTP local.
 */
class UpdatesTest {
	/** Serveur local. */
	private lateinit var server: HttpServer

	/** Dossier temporaire des téléchargements. */
	private lateinit var temp: File

	/** Réponse servie pour la release. */
	private var release = ""

	/** APK servi. */
	private val kPayload = ByteArray(300_000) { (it % 251).toByte() }

	/**
	 * Réponse de l'API de GitHub, réduite aux champs lus.
	 */
	private fun releaseJson(inTag: String, inDigest: String = "sha256:" + sha(kPayload)) = """
		{"tag_name": "$inTag", "name": "ChessPlus", "draft": false,
		 "assets": [
			{"name": "notes.txt", "size": 12, "digest": "sha256:ABCD", "browser_download_url": "https://exemple/notes"},
			{"name": "ChessPlus-3.1.0.apk", "size": ${kPayload.size}, "digest": "$inDigest", "browser_download_url": "${url("/apk")}"},
			{"name": "sans adresse"}
		 ]}"""

	/**
	 * Empreinte SHA-256 en hexadécimal.
	 */
	private fun sha(inBytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(inBytes).joinToString("") { "%02x".format(it) }

	/**
	 * Adresse d'un chemin du serveur local.
	 */
	private fun url(inPath: String) = "http://127.0.0.1:${server.address.port}$inPath"

	/**
	 * Démarre le serveur : /latest (release), /apk (fichier), /absent (404), /erreur (500).
	 */
	@BeforeTest
	fun start() {
		temp = Files.createTempDirectory("maj").toFile()
		server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
		server.createContext("/latest") { vExchange ->
			val vBytes = release.toByteArray()
			vExchange.sendResponseHeaders(200, vBytes.size.toLong())
			vExchange.responseBody.use { it.write(vBytes) }
		}
		server.createContext("/apk") { vExchange ->
			vExchange.sendResponseHeaders(200, kPayload.size.toLong())
			vExchange.responseBody.use { it.write(kPayload) }
		}
		server.createContext("/absent") { vExchange -> vExchange.sendResponseHeaders(404, -1); vExchange.close() }
		server.createContext("/erreur") { vExchange -> vExchange.sendResponseHeaders(500, -1); vExchange.close() }
		server.start()
	}

	/**
	 * Arrête le serveur et efface le dossier temporaire.
	 */
	@AfterTest
	fun stop() {
		server.stop(0)
		temp.deleteRecursively()
	}

	/**
	 * Comparaison des versions, nombre par nombre.
	 */
	@Test
	fun versions() {
		assertTrue(isNewer("3.1.0", "3.0.0"))
		assertTrue(isNewer("3.10.0", "3.9.0"))
		assertTrue(isNewer("v4.0", "3.12.1"))
		assertTrue(isNewer("3.0.1", "3.0"))
		assertFalse(isNewer("3.0.0", "3.0.0"))
		assertFalse(isNewer("3.0", "3.0.0"))
		assertFalse(isNewer("2.9.0", "3.0.0"))
		assertFalse(isNewer("3.9.0", "3.10.0"))
	}

	/**
	 * Lecture de la release : tag sans « v », fichiers lisibles avec leur empreinte ; réponse illisible ou sans tag : null.
	 */
	@Test
	fun parsing() {
		val vRelease = assertNotNull(parseRelease(releaseJson("v3.1.0")))
		assertEquals("3.1.0", vRelease.version)
		assertEquals(listOf("notes.txt", "ChessPlus-3.1.0.apk"), vRelease.assets.map { it.name })
		assertEquals("abcd", vRelease.assets[0].sha256)
		assertEquals(kPayload.size.toLong(), vRelease.assets[1].size)
		assertNull(parseRelease("pas du json"))
		assertNull(parseRelease("""{"name": "sans tag"}"""))
		assertEquals(emptyList(), assertNotNull(parseRelease("""{"tag_name": "v3.2.0", "assets": "bizarre"}""")).assets)
	}

	/**
	 * Offre : APK de la release, version ignorée, release pas plus récente, release sans APK.
	 */
	@Test
	fun offers() {
		val vRelease = Release("3.1.0", listOf(ReleaseAsset("notes.txt", 5L, "u", null), ReleaseAsset("ChessPlus-3.1.0.apk", 7L, "v", null)))
		assertEquals("ChessPlus-3.1.0.apk", assertNotNull(updateOffer(vRelease, "3.0.0")).asset.name)
		assertNull(updateOffer(vRelease, "3.0.0", inIgnored = "3.1.0"))
		assertEquals("3.1.0", assertNotNull(updateOffer(vRelease, "3.0.0", inIgnored = "3.0.5")).version)
		assertNull(updateOffer(vRelease, "3.1.0"))
		assertNull(updateOffer(vRelease.copy(assets = vRelease.assets.take(1)), "3.0.0"))
	}

	/**
	 * Vérification par le réseau : offre trouvée ; 404, erreur 500 ou serveur injoignable : pas d'offre, sans exception.
	 */
	@Test
	fun check() = runBlocking<Unit> {
		release = releaseJson("v3.1.0")
		val vCheck = checkUpdate(GitHubReleaseSource(url("/latest")), "3.0.0")
		assertEquals("3.1.0", (vCheck as UpdateCheck.Available).offer.version)
		assertEquals(UpdateCheck.UpToDate, checkUpdate(GitHubReleaseSource(url("/latest")), "3.1.0"))
		assertEquals(UpdateCheck.UpToDate, checkUpdate(GitHubReleaseSource(url("/latest")), "3.0.0", "3.1.0"))
		assertEquals(UpdateCheck.Unreachable, checkUpdate(GitHubReleaseSource(url("/absent")), "3.0.0"))
		assertEquals(UpdateCheck.Unreachable, checkUpdate(GitHubReleaseSource(url("/erreur")), "3.0.0"))
		assertEquals(UpdateCheck.Unreachable, checkUpdate(GitHubReleaseSource("http://127.0.0.1:1/latest"), "3.0.0"))
	}

	/**
	 * Téléchargement : fichier complet, empreinte juste, progression jusqu'à 1 ; empreinte fausse :
	 * refus, rien ne reste sur le disque.
	 */
	@Test
	fun download() = runBlocking<Unit> {
		release = releaseJson("v3.1.0")
		val vAsset = assertNotNull(parseRelease(release)).assets.first { it.name.endsWith(".apk") }
		val vSteps = mutableListOf<Float>()
		val vFile = downloadAsset(vAsset, File(temp, "maj/ChessPlus-3.1.0.apk")) { vSteps += it }
		assertTrue(vFile.readBytes().contentEquals(kPayload))
		assertEquals(1f, vSteps.last())
		assertTrue(vSteps.zipWithNext().all { (vA, vB) -> vB >= vA })
		val vTarget = File(temp, "faux.apk")
		val vError = assertFailsWith<IOException> { downloadAsset(vAsset.copy(sha256 = "0".repeat(64)), vTarget) }
		assertTrue(vError.message.orEmpty().contains("altéré"))
		assertFalse(vTarget.exists())
		assertFalse(File(temp, "faux.apk.part").exists())
	}
}
