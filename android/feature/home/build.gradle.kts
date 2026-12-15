plugins {
    alias(libs.plugins.moneytracker.android.feature)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.feature.home"
}

dependencies {
    implementation(project(":core:data"))
    implementation(libs.androidx.paging.compose)
    testImplementation(libs.androidx.paging.testing)
}
