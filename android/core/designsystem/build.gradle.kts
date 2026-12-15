plugins {
    alias(libs.plugins.moneytracker.android.library)
    alias(libs.plugins.moneytracker.android.compose)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.core.designsystem"
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.compose.foundation)
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.animation)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.core.ktx)
}
