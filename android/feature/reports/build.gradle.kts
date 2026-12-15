plugins {
    alias(libs.plugins.moneytracker.android.feature)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.feature.reports"
}

dependencies {
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
}
