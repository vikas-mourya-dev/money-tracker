plugins {
    alias(libs.plugins.moneytracker.android.feature)
    alias(libs.plugins.moneytracker.screenshot)
}

android {
    namespace = "com.vbm.money.tracker.feature.more"
}

dependencies {
    implementation(project(":core:datastore"))
    implementation(project(":core:data"))
}
