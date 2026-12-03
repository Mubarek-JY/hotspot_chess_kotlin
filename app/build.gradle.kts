import java.io.File
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.hotspotchess"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.hotspotchess"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Debug-signed so the release APK installs for testing. Use your own keystore to publish.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libstockfish.so"
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

}

val stockfishJniDir = layout.buildDirectory.dir("generated/stockfish-jni")
android.sourceSets.getByName("main").jniLibs.srcDir(stockfishJniDir)

// Fetch Stockfish only when building the app. It is embedded in the APK so it works offline.
val prepareStockfish by tasks.registering {
    val targets = listOf(
        "arm64-v8a" to "stockfish-android-arm64-universal.tar.gz",
        "armeabi-v7a" to "stockfish-android-armv7-neon.tar.gz"
    )
    outputs.files(targets.map { (abi, _) -> stockfishJniDir.map { it.file("$abi/libstockfish.so") } })
    doLast {
        for ((abi, archiveName) in targets) {
            val binary = stockfishJniDir.get().file("$abi/libstockfish.so").asFile
            if (binary.isFile) continue
            val archive = File(temporaryDir, archiveName)
            if (!archive.isFile || archive.length() < 70_000_000L) {
                val part = File(temporaryDir, "$archiveName.part")
                val url = "https://github.com/official-stockfish/Stockfish/releases/download/sf_19/$archiveName"
                val curlResult = project.exec {
                    isIgnoreExitValue = true
                    commandLine(
                        "curl", "-fL", "-C", "-", "--retry", "5", "--retry-delay", "3",
                        "--connect-timeout", "20", "-o", part.absolutePath, url
                    )
                }
                if (curlResult.exitValue != 0 || !part.isFile || part.length() < 70_000_000L) {
                    val connection = URL(url)
                        .openConnection().apply { connectTimeout = 30_000; readTimeout = 180_000 }
                    connection.getInputStream().use { input ->
                        part.outputStream().use { outputStream -> input.copyTo(outputStream) }
                    }
                }
                if (!part.renameTo(archive)) {
                    part.copyTo(archive, overwrite = true)
                    part.delete()
                }
            }
            val extracted = File(temporaryDir, "stockfish-extracted-$abi").apply {
                deleteRecursively()
                mkdirs()
            }
            project.exec { commandLine("tar", "-xzf", archive.absolutePath, "-C", extracted.absolutePath) }
            val engine = extracted.walkTopDown()
                .filter { it.isFile && it.length() > 10_000_000L }
                .maxByOrNull { it.length() }
                ?: error("No Stockfish executable found in $archiveName")
            binary.parentFile.mkdirs()
            engine.copyTo(binary, overwrite = true)
        }
    }
}
tasks.named("preBuild").configure { dependsOn(prepareStockfish) }

// ZXing embedded calls AndroidX ContextCompat/ActivityCompat at runtime for camera permissions.
dependencies {
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("androidx.core:core:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
