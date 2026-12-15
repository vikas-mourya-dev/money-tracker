plugins {
    alias(libs.plugins.moneytracker.android.feature)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.feature.planning"
}

dependencies {
    implementation(project(":core:data"))
}
