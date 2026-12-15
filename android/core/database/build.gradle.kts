plugins {
    alias(libs.plugins.moneytracker.android.library)
    alias(libs.plugins.moneytracker.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "com.vbm.money.tracker.core.database"
    testOptions.unitTests.isIncludeAndroidResources = true
}

room {
    // Exported schemas are checked in, so every migration can be tested against the real old schema.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    api(libs.androidx.room.runtime)
    api(libs.androidx.room.ktx)
    api(libs.androidx.room.paging)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.turbine)
}
