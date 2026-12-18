import java.util.Properties

plugins {
    alias(libs.plugins.moneytracker.android.application)
    alias(libs.plugins.moneytracker.android.compose)
    alias(libs.plugins.moneytracker.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Private build settings live in local.properties (not committed) or as -P flags.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun setting(name: String, fallback: String = ""): String =
    (providers.gradleProperty(name).orNull ?: localProps.getProperty(name) ?: fallback).replace("\"", "")

// Release signing: set these four in local.properties (never commit the keystore or passwords).
val releaseKeystore = setting("moneytracker.signing.storeFile")

android {
    namespace = "com.vbm.money.tracker"

    signingConfigs {
        if (releaseKeystore.isNotEmpty()) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = setting("moneytracker.signing.storePassword")
                keyAlias = setting("moneytracker.signing.keyAlias")
                keyPassword = setting("moneytracker.signing.keyPassword")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "com.vbm.money.tracker"
        versionCode = 10
        versionName = "1.0.0"
        // Web OAuth client id for Sign in with Google; leave empty to hide the Google button.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${setting("moneytracker.googleWebClientId")}\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // 10.0.2.2 is the computer running the Android emulator.
            buildConfigField(
                "String", "SERVER_ADDRESS",
                "\"${setting("moneytracker.serverAddress", "http://10.0.2.2:8080/money-tracker/")}\"",
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without a keystore in local.properties the release build is signed with the debug key,
            // which is fine for trying it on a phone but can't be uploaded to Play.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            buildConfigField("String", "SERVER_ADDRESS", "\"${setting("moneytracker.serverAddress")}\"")
        }
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:datastore"))
    implementation(project(":core:model"))
    implementation(project(":feature:home"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:reports"))
    implementation(project(":feature:more"))
    implementation(project(":feature:transactions"))
    implementation(project(":feature:sources"))
    implementation(project(":feature:categories"))
    implementation(project(":feature:onboarding"))
    implementation(project(":core:data"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:support"))
    implementation(project(":feature:planning"))
    implementation(project(":feature:debts"))
    implementation(libs.androidx.biometric)
    // Only for the theme: the fingerprint dialog on Android 8 and 9 is an AppCompat dialog.
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
}
