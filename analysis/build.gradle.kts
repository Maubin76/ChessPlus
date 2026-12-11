import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

// Module :analysis : analyse des parties (protocole UCI du moteur, classification des coups, précision,
// client Chess.com), repris d'AnalyzePlus. Sans Android ni Room ; le code qui utilise une bibliothèque
// Java (processus du moteur, chesslib, réseau) vit dans jvmShared.
plugins {
	alias(libs.plugins.kotlin.multiplatform)
	alias(libs.plugins.android.kmp.library)
}

kotlin {
	jvmToolchain(21)

	android {
		namespace = "com.chessplus.analysis"
		compileSdk = libs.versions.android.compileSdk.get().toInt()
		minSdk = libs.versions.android.minSdk.get().toInt()
		compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
		withHostTest {}
	}

	jvm {
		compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
	}

	// Source set intermédiaire jvmShared, partagé par Android et la JVM (même organisation que :core).
	@OptIn(ExperimentalKotlinGradlePluginApi::class)
	applyDefaultHierarchyTemplate {
		common {
			group("jvmShared") {
				// withAndroidTarget() ne reconnaît pas la cible du plugin com.android.kotlin.multiplatform.library.
				withCompilations {
					it.platformType == KotlinPlatformType.jvm || it.platformType == KotlinPlatformType.androidJvm
				}
			}
		}
	}

	sourceSets {
		commonMain.dependencies {
			implementation(project(":core"))
			implementation(libs.kotlinx.coroutines.core)
			implementation(libs.kotlinx.serialization.json)
		}
		commonTest.dependencies {
			implementation(libs.kotlin.test)
		}
		getByName("jvmSharedMain").dependencies {
			implementation(libs.chesslib)
		}
	}
}
