import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.net.URI
import java.security.MessageDigest
import java.util.Properties
import javax.inject.Inject

// Module :app : application Android (écrans, navigation, ViewModels).
// AGP 9 intègre le support Kotlin : le plugin org.jetbrains.kotlin.android n'est pas appliqué.
plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.compose.screenshot)
}

// Clé de signature de la version release : lue dans le gradle.properties de l'utilisateur ou dans
// local.properties (jamais versionnés), comme pour PatrimoinePlus. Absente : la release est signée
// avec la clé de debug, ce qui suffit pour l'installer sur son téléphone.
val kLocal = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) } }
val kSigning = { inName: String -> (findProperty("chessplus.$inName") ?: kLocal.getProperty("chessplus.$inName"))?.toString() }
val kKeystore = kSigning("keystore")?.let { file(it) }?.takeIf { it.exists() }

android {
	namespace = "com.chessplus.app"
	compileSdk = libs.versions.android.compileSdk.get().toInt()

	defaultConfig {
		applicationId = "com.chessplus.app"
		minSdk = libs.versions.android.minSdk.get().toInt()
		targetSdk = libs.versions.android.targetSdk.get().toInt()
		versionCode = property("chessplus.versionCode").toString().toInt()
		versionName = property("chessplus.version").toString()
	}

	signingConfigs {
		if (kKeystore != null) {
			create("publication") {
				storeFile = kKeystore
				storePassword = kSigning("keyPassword")
				keyAlias = kSigning("keyAlias")
				keyPassword = kSigning("keyPassword")
			}
		}
	}

	buildTypes {
		release {
			isMinifyEnabled = true
			isShrinkResources = true
			signingConfig = signingConfigs.findByName("publication") ?: signingConfigs.getByName("debug")
			proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
			// Bibliothèques natives (SQLite intégré, Compose) pour les téléphones 64 bits ARM seulement :
			// tous les téléphones récents, dont le Galaxy S24. -Pchessplus.allAbis garde toutes les
			// architectures (test de l'APK release sur un émulateur x86_64 en CI).
			if (findProperty("chessplus.allAbis") == null) {
				ndk { abiFilters += "arm64-v8a" }
			}
		}
	}

	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_17
		targetCompatibility = JavaVersion.VERSION_17
	}

	buildFeatures {
		compose = true
	}

	// Captures des maquettes : ./gradlew :app:updateDebugScreenshotTest
	experimentalProperties["android.experimental.enableScreenshotTest"] = true

	testOptions {
		// Exigé par le rendu des @Preview (ressources compilées disponibles hors appareil).
		unitTests.isIncludeAndroidResources = true
	}

	packaging {
		jniLibs {
			// Stockfish est un exécutable lancé comme processus : il doit être extrait sur le
			// téléphone (dossier nativeLibraryDir), et non lu directement dans l'APK.
			useLegacyPackaging = true
			// Binaire officiel déjà allégé : pas de passage par l'outil strip du NDK (non installé).
			keepDebugSymbols += "**/libstockfish.so"
		}
	}
}

// Stockfish officiel pour Android ARM 64 bits (réseaux NNUE intégrés), repris d'AnalyzePlus. Trop gros
// pour le dépôt (100 Mo) : téléchargé au premier build, vérifié par son empreinte, puis gardé dans le
// cache Gradle (et dans le cache de la CI).
val kStockfishVersion = "sf_19"
val kStockfishArchive = "stockfish-android-arm64-universal.tar.gz"
val kStockfishSha256 = "ebb24051aa4a222b4daaf049b882ecf1163d370c128fe02316602643f4d5e426"

/**
 * Télécharge l'archive officielle de Stockfish et en extrait le binaire (renommé libstockfish.so,
 * pour être installé avec les bibliothèques natives) et sa licence (GPLv3, affichée par l'application).
 */
abstract class DownloadStockfishTask : DefaultTask() {
	/** Adresse de l'archive. */
	@get:Input
	abstract val url: Property<String>

	/** Empreinte SHA-256 attendue de l'archive. */
	@get:Input
	abstract val sha256: Property<String>

	/** Copie locale de l'archive, partagée entre les builds propres. */
	@get:Internal
	abstract val archive: RegularFileProperty

	/** Bibliothèques natives générées (arm64-v8a/libstockfish.so). */
	@get:OutputDirectory
	abstract val jniLibsDir: DirectoryProperty

	/** Ressources générées (licence de Stockfish). */
	@get:OutputDirectory
	abstract val assetsDir: DirectoryProperty

	/** Lecture des archives tar.gz. */
	@get:Inject
	abstract val archiveOperations: ArchiveOperations

	/** Copie de fichiers. */
	@get:Inject
	abstract val fileSystemOperations: FileSystemOperations

	/**
	 * Télécharge l'archive si besoin, vérifie son empreinte et extrait les fichiers utiles.
	 */
	@TaskAction
	fun extract() {
		val vArchive = archive.get().asFile
		if (!vArchive.exists() || sha256Of(vArchive) != sha256.get()) {
			vArchive.parentFile.mkdirs()
			val vPartial = File(vArchive.path + ".part")
			logger.lifecycle("Téléchargement de Stockfish : ${url.get()}")
			URI(url.get()).toURL().openStream().use { vInput -> vPartial.outputStream().use { vInput.copyTo(it) } }
			val vActual = sha256Of(vPartial)
			if (vActual != sha256.get()) {
				vPartial.delete()
				throw GradleException("Empreinte de Stockfish inattendue : $vActual")
			}
			vPartial.renameTo(vArchive)
		}
		val vTree = archiveOperations.tarTree(archiveOperations.gzip(vArchive))
		fileSystemOperations.sync {
			from(vTree) {
				include("stockfish/stockfish-android-arm64-universal")
				eachFile { path = "arm64-v8a/libstockfish.so" }
			}
			into(jniLibsDir)
			includeEmptyDirs = false
		}
		fileSystemOperations.sync {
			from(vTree) {
				include("stockfish/Copying.txt")
				eachFile { path = "stockfish-license.txt" }
			}
			into(assetsDir)
			includeEmptyDirs = false
		}
	}

	/**
	 * Calcule l'empreinte SHA-256 d'un fichier, en hexadécimal minuscule.
	 */
	private fun sha256Of(inFile: File): String {
		val vDigest = MessageDigest.getInstance("SHA-256")
		inFile.inputStream().use { vInput ->
			val vBuffer = ByteArray(1 shl 16)
			while (true) {
				val vRead = vInput.read(vBuffer)
				if (vRead < 0) break
				vDigest.update(vBuffer, 0, vRead)
			}
		}
		return vDigest.digest().joinToString("") { "%02x".format(it) }
	}
}

val downloadStockfish = tasks.register<DownloadStockfishTask>("downloadStockfish") {
	url.set("https://github.com/official-stockfish/Stockfish/releases/download/$kStockfishVersion/$kStockfishArchive")
	sha256.set(kStockfishSha256)
	archive.set(File(gradle.gradleUserHomeDir, "caches/chessplus/stockfish/$kStockfishVersion-$kStockfishArchive"))
	jniLibsDir.set(layout.buildDirectory.dir("generated/stockfish/jniLibs"))
	assetsDir.set(layout.buildDirectory.dir("generated/stockfish/assets"))
}

androidComponents {
	onVariants { inVariant ->
		inVariant.sources.jniLibs?.addGeneratedSourceDirectory(downloadStockfish, DownloadStockfishTask::jniLibsDir)
		inVariant.sources.assets?.addGeneratedSourceDirectory(downloadStockfish, DownloadStockfishTask::assetsDir)
	}
}

kotlin {
	jvmToolchain(21)
	compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
	implementation(project(":core"))
	implementation(project(":data"))
	implementation(project(":analysis"))
	implementation(libs.kotlinx.serialization.json)

	implementation(libs.androidx.core.ktx)
	implementation(libs.androidx.activity.compose)
	implementation(libs.androidx.lifecycle.runtime.compose)
	implementation(libs.androidx.lifecycle.viewmodel.compose)
	implementation(platform(libs.compose.bom))
	implementation(libs.compose.ui)
	implementation(libs.compose.ui.graphics)
	implementation(libs.compose.ui.tooling.preview)
	implementation(libs.compose.material3)
	debugImplementation(libs.compose.ui.tooling)

	screenshotTestImplementation(libs.screenshot.validation.api)
	screenshotTestImplementation(libs.compose.ui.tooling)

	testImplementation(libs.kotlin.test.junit)
	testImplementation(libs.junit)
}

// Le rendu des @Preview (plugin com.android.compose.screenshot) exige des tests unitaires sur chaque variante.
androidComponents {
	beforeVariants(selector().withBuildType("release")) { inVariant ->
		inVariant.hostTests[com.android.build.api.variant.HostTestBuilder.UNIT_TEST_TYPE]?.enable = true
	}
}
