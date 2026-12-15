plugins {
    alias(libs.plugins.moneytracker.android.application)
    alias(libs.plugins.moneytracker.android.compose)
    alias(libs.plugins.moneytracker.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.vbm.money.tracker"

    defaultConfig {
        applicationId = "com.vbm.money.tracker"
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signing is added when the Play Store account exists; until then release builds use the debug key.
            signingConfig = signingConfigs.getByName("debug")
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
