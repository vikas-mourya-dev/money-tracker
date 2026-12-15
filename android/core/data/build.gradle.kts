plugins {
    alias(libs.plugins.moneytracker.android.library)
    alias(libs.plugins.moneytracker.hilt)
}

android {
    namespace = "com.vbm.money.tracker.core.data"
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    api(project(":core:model"))
    api(project(":core:database"))
    api(project(":core:datastore"))
    api(libs.androidx.paging.runtime)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.turbine)
    testImplementation(libs.androidx.paging.testing)
}
