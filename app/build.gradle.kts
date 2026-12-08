import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val local = rootProject.file("local.properties")
    if (local.exists()) local.inputStream().use { load(it) }
}

// Release signing: "signing.properties" in local.properties is the path of a file with
// storeFile, storePassword, keyAlias and keyPassword. In CI the release workflow gives the keystore's path
// and its password (PRESTO_RELEASE_KEYSTORE, PRESTO_RELEASE_PASSWORD, from the RELEASE_KEYSTORE* secrets).
// Without either, release builds are unsigned.
val signingProps = Properties().apply {
    val path = localProps.getProperty("signing.properties")
    if (path != null && file(path).exists()) file(path).inputStream().use { load(it) }
    val keystore = System.getenv("PRESTO_RELEASE_KEYSTORE")?.takeIf { it.isNotBlank() && file(it).exists() }
    val password = System.getenv("PRESTO_RELEASE_PASSWORD")?.takeIf { it.isNotBlank() }
    if (keystore != null && password != null) {
        setProperty("storeFile", keystore)
        setProperty("storePassword", password)
        setProperty("keyAlias", "presto")
        setProperty("keyPassword", password)
    }
}

// A release's version comes from its tag (v1.2.3 → 1.2.3, code 10203), given by the release workflow.
// Builds without it are development builds before the first release.
val releaseVersion = System.getenv("PRESTO_VERSION")?.removePrefix("v")?.takeIf { Regex("""\d+\.\d+\.\d+""").matches(it) }
val releaseVersionCode = releaseVersion?.split('.')?.map(String::toInt)?.let { (major, minor, patch) -> major * 10000 + minor * 100 + patch }

// Presto's Telegram keys (api_id/api_hash, from my.telegram.org): they identify the app, not an account.
// Official builds get them from a GitHub Actions secret (TELEGRAM_API_ID/TELEGRAM_API_HASH); who builds
// from source puts their own in local.properties (telegram.apiId/telegram.apiHash). Never in the repo.
// Without them the app asks for custom keys before the phone number.
val telegramApiId = System.getenv("TELEGRAM_API_ID")?.takeIf { it.isNotBlank() } ?: localProps.getProperty("telegram.apiId") ?: "0"
val telegramApiHash = System.getenv("TELEGRAM_API_HASH")?.takeIf { it.isNotBlank() } ?: localProps.getProperty("telegram.apiHash") ?: ""

// The commit a debug build comes from, in its version.
val gitCommit = runCatching {
    providers.exec { commandLine("git", "rev-parse", "--short", "HEAD") }.standardOutput.asText.get().trim()
}.getOrDefault("")

android {
    namespace = "app.presto"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.presto"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = releaseVersionCode ?: 1
        versionName = releaseVersion ?: "0.0.1-dev"
        buildConfigField("int", "TELEGRAM_API_ID", telegramApiId.toIntOrNull()?.toString() ?: "0")
        buildConfigField("String", "TELEGRAM_API_HASH", "\"${telegramApiHash.filter { it.isLetterOrDigit() }}\"")
        // TDLib is native: only the ABI of today's phones, like DroidNux.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        // CI: the debug key from the DEBUG_KEYSTORE secret, by path, so every APK has the same signature
        // and installs over the last one. Locally: Android's usual ~/.android/debug.keystore.
        System.getenv("PRESTO_DEBUG_KEYSTORE")?.let(::file)?.takeIf { it.exists() }?.let { keystore ->
            getByName("debug") {
                storeFile = keystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        if (!signingProps.isEmpty) {
            create("release") {
                storeFile = file(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // Not debuggable: ART then compiles the app as in a release, and Compose stops lagging on touch.
            // Nobody attaches a debugger to it; the log shared from the settings doesn't need it.
            isDebuggable = false
            if (gitCommit.isNotEmpty()) versionNameSuffix = "+$gitCommit"
        }
        release {
            if (!signingProps.isEmpty) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.car.app)
    implementation(libs.androidx.car.app.projected)
    implementation(libs.tdl.coroutines)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
}

