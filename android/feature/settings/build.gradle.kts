plugins {
    alias(libs.plugins.moneytracker.android.feature)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.feature.settings"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:datastore"))
    implementation(libs.androidx.biometric)
}
