plugins {
    alias(libs.plugins.moneytracker.android.library)
    alias(libs.plugins.moneytracker.hilt)
}

android {
    namespace = "com.vbm.money.tracker.core.datastore"
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.turbine)
}
