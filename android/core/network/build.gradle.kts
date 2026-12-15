plugins {
    alias(libs.plugins.moneytracker.android.library)
    alias(libs.plugins.moneytracker.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.vbm.money.tracker.core.network"
}

dependencies {
    api(libs.okhttp)
    api(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
