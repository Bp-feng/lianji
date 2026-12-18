import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

// The Supabase project for the account, sync and the server AI, and the web version's address: in
// local.properties (not in git; see README), or in the environment (LIANJI_SUPABASE_URL, …). Left empty, as
// in the published code, the app has no account, sync, server AI or web link: it works offline, with the
// user's own AI key. Only the publishable key goes here, never the secret one.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

fun lianjiSetting(name: String, env: String): String {
    val value = (localProperties.getProperty(name) ?: System.getenv(env) ?: "").trim()
    require('"' !in value && '\\' !in value) { "$name: no quotes or backslashes" }
    require(!value.startsWith("sb_secret_")) { "$name: that is the secret key; the app takes the publishable one (sb_publishable_…)" }
    return value
}

android {
    namespace = "com.gymlog.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.fengbaipin.fit"
        minSdk = 31
        targetSdk = 36
        // versionCode scheme: major*10000 + minor*100 + patch. Bump both on every release.
        versionCode = 10000
        versionName = "1.0.0"

        buildConfigField("String", "SUPABASE_URL", "\"${lianjiSetting("lianji.supabase.url", "LIANJI_SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${lianjiSetting("lianji.supabase.key", "LIANJI_SUPABASE_KEY")}\"")
        buildConfigField("String", "WEB_URL", "\"${lianjiSetting("lianji.web.url", "LIANJI_WEB_URL")}\"")
    }

    val keystoreFile = System.getenv("KEYSTORE_FILE")
    if (keystoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8: drop unused code and resources (mostly library code; the APK was ~48 MB).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (keystoreFile != null) {
                signingConfigs.getByName("release")
            } else {
                null
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The tests read the app's texts in Chinese, whatever this computer's language (LanguageTest has the English).
    testOptions.unitTests.all { it.systemProperty("user.language", "zh") }
}

// The Anthropic SDK is built with a newer Kotlin and asks for its standard library (2.3); that one breaks
// this project's Kotlin 2.2 compiler and Room's KSP. Keep the standard library and kotlin-reflect at the
// compiler's own version (CoachApi tests run the SDK on it: ClaudeCallTest).
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && (requested.name.startsWith("kotlin-stdlib") || requested.name == "kotlin-reflect")) {
            useVersion(libs.versions.kotlin.get())
            because("the compiler is Kotlin ${libs.versions.kotlin.get()}")
        }
    }
}

ksp {
    // Keep a JSON copy of every database version so future migrations can be checked against it.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    // viewModel() for the 饮食 page; the version navigation-compose already brings in.
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.vico.compose.m3)
    implementation(libs.kotlinx.serialization.json)
    // Follow-along videos: B站 streams play in Media3; the QR code for B站 sign-in comes from ZXing.
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.zxing.core)
    // Claude in the own-key mode, where the phone asks the AI itself (data/ai/ClaudeCall.kt): Anthropic's official SDK.
    implementation(libs.anthropic.java)
    testImplementation(libs.junit)
    // Real SQLite in JVM tests, for the sync triggers (the same driver Room's compiler uses).
    testImplementation("org.xerial:sqlite-jdbc:3.41.2.2")
}
