plugins {
    alias(libs.plugins.moneytracker.android.feature)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.feature.sources"
}

dependencies {
    implementation(project(":core:data"))
}
