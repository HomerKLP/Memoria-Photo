import com.android.tools.profgen.ArtProfile
import com.android.tools.profgen.ArtProfileSerializer
import com.android.tools.profgen.MetadataVersion

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.android.compose.screenshot")
    id("androidx.baselineprofile")
}

android {
    namespace = "app.memoria"
    compileSdk = 37
    // CI smoke test (-PreleaseSmoke): test the minified release with the debug key on an emulator
    val releaseSmoke = providers.gradleProperty("releaseSmoke").isPresent

    defaultConfig {
        applicationId = "app.memoria"
        minSdk = 33
        targetSdk = 36
        versionCode = 28
        versionName = "0.23.1"
        if (releaseSmoke) testProguardFiles("proguard-test.pro")
        manifestPlaceholders["appName"] = "Memoria"
        ndk { abiFilters += "arm64-v8a" } // Android 13+ phones and the Mac emulator are arm64
    }
    buildTypes {
        // its own package, so debug and release sit side by side on the phone, each with its own data
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appName"] = "Memoria Debug"
            // CI only (-Pcoverage): it slows the debug app, so phone builds stay without it
            enableUnitTestCoverage = providers.gradleProperty("coverage").isPresent
            enableAndroidTestCoverage = providers.gradleProperty("coverage").isPresent
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseSmoke) {
                signingConfig = signingConfigs.getByName("debug")
                proguardFiles("proguard-smoke.pro")
            }
        }
    }
    if (releaseSmoke) testBuildType = "release"
    // standard: GitHub releases, with the in-app updater. foss: no updater and no install permission
    flavorDimensions += "channel"
    productFlavors {
        create("standard") {
            dimension = "channel"
            buildConfigField("boolean", "UPDATER_ENABLED", "true")
        }
        create("foss") {
            dimension = "channel"
            applicationId = "io.github.homerklp.memoria"
            buildConfigField("boolean", "UPDATER_ENABLED", "false")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    experimentalProperties["android.experimental.enableScreenshotTest"] = true
    testOptions {
        unitTests.isReturnDefaultValues = true // android.jar stubs (LruCache in Photos.kt) return defaults instead of throwing
        unitTests.isIncludeAndroidResources = true // Robolectric tests read the app's strings and fonts
    }
    // Room writes schemas/app.memoria.data.Db/<version>.json; MigrationTest builds old databases from them
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
    packaging {
        jniLibs.useLegacyPackaging = true
    }
    lint {
        baseline = file("lint-baseline.xml")
        warningsAsErrors = true
        // arm64 only on purpose: phones and the Mac emulator (ndk abiFilters)
        disable += "ChromeOsAbiSupport"
        // style hint only: KTX would touch 15 files for no behavior change
        disable += "UseKtx"
        // new releases change these messages, so CI would fail with no code change
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// On CI (Linux) a few text-edge pixels come out 1/255 off the Mac's baselines: up to 0.03% by the plugin's similarity score,
// and 0.2% on ViewerMoreLandscape's greyed label. The Mac still compares exactly. The plugin's DSL has no setting for it with AGP 9,
// so it goes on the task.
tasks.withType<com.android.compose.screenshot.tasks.PreviewScreenshotValidationTask>().configureEach {
    testEngineInput.threshold.set(if (providers.environmentVariable("CI").isPresent) 0.003f else 0f)
}

// AGP adds JaCoCo only with -Pcoverage. Robolectric loads the app's classes itself, and JaCoCo counts them only with this.
plugins.withId("jacoco") {
    tasks.withType<Test>().configureEach {
        extensions.configure<JacocoTaskExtension> {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}

// LiteRT 2.3.0 pulls in Google Play AI Delivery (closed, alpha), a way to download models from Play.
// Memoria downloads its models from GitHub instead and never calls it, so it is left out of the APK.
configurations.configureEach { exclude(group = "com.google.android.play") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    // the open screens: each keeps its saved state and ViewModels until it closes
    implementation(libs.navigation3.ui)
    implementation(libs.lifecycle.viewmodel.navigation3)
    implementation(libs.reorderable) // drag to reorder named people
    implementation(libs.litert)
    implementation(libs.litert.gpu)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work.runtime)
    // the fingerprint / phone PIN sheet for the locked folder
    implementation(libs.biometric)
    // EXIF reads: more tags and bug fixes than the platform ExifInterface
    implementation(libs.exifinterface)
    // the video player: hardware decode through the platform's MediaCodec, our own minimal controls
    implementation(libs.media3.exoplayer)
    // Installs baseline profiles (ours and the ones Compose/AndroidX ship) on first run
    implementation(libs.profileinstaller)
    // the Macrobenchmark module (:baselineprofile) generates our profile
    baselineProfile(project(":baselineprofile"))
    screenshotTestImplementation(libs.screenshot.validation.api)
    screenshotTestImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.tooling) // Android Studio's preview pane needs it

    // pure logic, no device (./gradlew test)
    testImplementation(libs.junit)
    // the real org.json in unit tests: android.jar's copy is a stub and would read nothing
    testImplementation(libs.json)
    // Android on the JVM: DAO and behavior tests run without an emulator
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.junit)
    // Compose UI tests on a device or emulator (./gradlew connectedStandardDebugAndroidTest)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    // 3.7.0: the version Compose pulls (3.5.0) crashes on API 37 (InputManager.getInstance is gone)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.room.testing)
    // room-testing needs serialization 1.8.1+, and the test APK must use the app's version (1.7.3 from Room)
    constraints { implementation(libs.kotlinx.serialization.core) }
    debugImplementation(libs.compose.ui.test.manifest)
}

// Write the generated profile into app/src/main/baseline-prof.txt, so it ships in the APK.
baselineProfile {
    saveInSrc = true
}

// Android 15+ compiles assets/art-profile/baseline.prof at install, also outside Play; assets/dexopt waits for the idle job (bugs.md).
abstract class ArtProfileTask : DefaultTask() {
    @get:InputFile abstract val profile: RegularFileProperty
    @get:InputFile abstract val metadata: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun write() {
        // AGP's profile is the old format plus metadata, for profileinstaller; ART wants it in its own (0.1.5)
        val prof = profile.get().asFile.inputStream().use { ArtProfile(it) }!!
        val meta = metadata.get().asFile.inputStream().use { ArtProfile(it) }!!
        val out = outputDir.file("art-profile/baseline.prof").get().asFile.apply { parentFile.mkdirs() }
        out.outputStream().use { prof.addMetadata(meta, MetadataVersion.V_002).save(it, ArtProfileSerializer.V0_1_5_S) }
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { v ->
        val cap = v.name.replaceFirstChar { it.uppercase() }
        val dir = layout.buildDirectory.dir("intermediates")
        val task = tasks.register<ArtProfileTask>("artProfile$cap") {
            dependsOn("compile${cap}ArtProfile")
            profile.set(dir.map { it.file("binary_art_profile/${v.name}/compile${cap}ArtProfile/baseline.prof") })
            metadata.set(dir.map { it.file("binary_art_profile_metadata/${v.name}/compile${cap}ArtProfile/baseline.profm") })
        }
        v.sources.assets?.addGeneratedSourceDirectory(task, ArtProfileTask::outputDir)
    }
}
