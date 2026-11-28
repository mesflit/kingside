import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.mesflit.kingside"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mesflit.kingside"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        // Debug key is used for release builds unless you provide your own keystore
        // via KINGSIDE_KEYSTORE / KINGSIDE_KEYSTORE_PASSWORD / KINGSIDE_KEY_ALIAS / KINGSIDE_KEY_PASSWORD.
        create("release") {
            val ks = System.getenv("KINGSIDE_KEYSTORE")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("KINGSIDE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KINGSIDE_KEY_ALIAS")
                keyPassword = System.getenv("KINGSIDE_KEY_PASSWORD")
            } else {
                val debug = signingConfigs.getByName("debug")
                storeFile = debug.storeFile
                storePassword = debug.storePassword
                keyAlias = debug.keyAlias
                keyPassword = debug.keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    packaging {
        // Engines are executables shipped as lib*.so – they must be extracted to nativeLibraryDir.
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests { isIncludeAndroidResources = true; all { it.systemProperty("roborazzi.test.record", "true"); it.maxHeapSize = "2g" } } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// ---------------------------------------------------------------------------
// Stockfish: downloaded from the official release at build time (GPLv3) so the
// repository stays small. Placed as jniLibs/<abi>/libengine_stockfish.so so Android
// extracts it to nativeLibraryDir where it may be executed.
// ---------------------------------------------------------------------------
val stockfishVersion = "sf_17.1"
val stockfishAbis = mapOf("arm64-v8a" to "armv8", "armeabi-v7a" to "armv7-neon")

val fetchStockfish by tasks.registering {
    val outDir = layout.projectDirectory.dir("src/main/jniLibs")
    outputs.dir(outDir)
    doLast {
        stockfishAbis.forEach { (abi, flavor) ->
            val target = outDir.file("$abi/libengine_stockfish.so").asFile
            if (target.exists() && target.length() > 1_000_000) return@forEach
            target.parentFile.mkdirs()
            val tar = File(temporaryDir, "stockfish-android-$flavor.tar")
            val url = "https://github.com/official-stockfish/Stockfish/releases/download/$stockfishVersion/stockfish-android-$flavor.tar"
            logger.lifecycle("Downloading $url")
            URI(url).toURL().openStream().use { input -> tar.outputStream().use { input.copyTo(it) } }
            val bin = tarTree(tar).matching { include("stockfish/stockfish-android-$flavor") }.singleFile
            bin.copyTo(target, overwrite = true)
        }
    }
}
tasks.named("preBuild") { dependsOn(fetchStockfish) }
