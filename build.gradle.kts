plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.screenshot) apply false
    alias(libs.plugins.baselineprofile) apply false
}

// A device test uninstalls the app afterwards, which wipes its DB and models, so it runs on an emulator only.
subprojects {
    tasks.matching { it.name.startsWith("connected") && it.name.endsWith("AndroidTest") }.configureEach {
        doFirst {
            check(System.getenv("ANDROID_SERIAL").orEmpty().startsWith("emulator-")) {
                "Device tests wipe the app's data: run them on an emulator with ANDROID_SERIAL=emulator-5554 (make layout does)"
            }
        }
    }
}
