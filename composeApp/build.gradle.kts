import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
        }

        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.9.2")
            implementation("androidx.core:core-ktx:1.13.1")
        }

        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
            // Offline speech recognition. Bundles native libraries for Windows, Linux and macOS.
            implementation("com.alphacephei:vosk:0.3.45")
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

android {
    namespace = "com.example.netlogger"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.netlogger"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
}

compose.desktop {
    application {
        mainClass = "com.example.netlogger.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            packageName = "NetControlLogger"
            // The installer version comes from version.txt in the project folder. build-installer.bat adds
            // one to the last number after each successful build, so a new installer always upgrades the old one.
            packageVersion = rootProject.file("version.txt").readText().trim()
            description = "ARES net control logger"
            vendor = "NoBARC"

            // Everything under appResources/common (the Vosk speech model) is shipped inside the app,
            // and also found by "gradlew run" through the compose.application.resources.dir property.
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appResources"))

            // Ship the whole Java runtime so nothing the speech library needs is left out.
            includeAllModules = true

            windows {
                menuGroup = "Net Control Logger"
                shortcut = true
                dirChooser = true
                // Installs for the current user only, so no administrator prompt is needed.
                perUserInstall = true
                // Keep this value the same in every release so a new installer upgrades the old one.
                upgradeUuid = "6f1c2a52-3b0e-4c57-9d0a-5a7e4d1b8c21"
            }
        }
    }
}
