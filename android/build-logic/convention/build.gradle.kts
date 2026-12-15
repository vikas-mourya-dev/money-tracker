plugins {
    `kotlin-dsl`
}

group = "com.vbm.money.tracker.buildlogic"

kotlin {
    jvmToolchain(21)
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "moneytracker.android.application"
            implementationClass = "AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "moneytracker.android.library"
            implementationClass = "AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "moneytracker.android.compose"
            implementationClass = "AndroidComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "moneytracker.android.feature"
            implementationClass = "AndroidFeatureConventionPlugin"
        }
        register("screenshot") {
            id = "moneytracker.screenshot"
            implementationClass = "ScreenshotConventionPlugin"
        }
        register("hilt") {
            id = "moneytracker.hilt"
            implementationClass = "HiltConventionPlugin"
        }
    }
}
