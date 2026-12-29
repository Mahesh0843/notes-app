plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.padnotes.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.padnotes.app"
        minSdk = 33
        targetSdk = 37
        versionCode = 10
        versionName = "0.10.0"
        // Tablets and the emulator. The other two would only make the app larger.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        warningsAsErrors = true
        // Newer releases must not turn an unchanged commit red.
        disable += listOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }

    // Test helpers that both kinds of tests use.
    for (tests in listOf("test", "androidTest")) sourceSets[tests].kotlin.directories += "src/sharedTest/kotlin"

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // The live pen layer needs a real Android surface: ./gradlew tabletDebugAndroidTest
        managedDevices.localDevices.create("tablet") {
            device = "Pixel Tablet"
            apiLevel = 35
            systemImageSource = "google"
            testedAbi = "x86_64"
        }
    }
}

// Each database version is recorded in git, so that migrations can be tested against the real thing.
room { schemaDirectory("$projectDir/schemas") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.ink.authoring)
    implementation(libs.ink.brush)
    implementation(libs.ink.geometry)
    implementation(libs.ink.rendering)
    implementation(libs.ink.storage)
    implementation(libs.ink.strokes)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.input.motionprediction)
    // Android can only make new PDFs from pictures. This adds ink to an existing one and keeps its text.
    implementation(libs.pdfbox.android)
    implementation(libs.mlkit.digital.ink)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    debugImplementation(libs.compose.ui.test.manifest)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}

// Unit tests create and draw real strokes with the desktop build of the ink library's native code.
val inkHost = configurations.create("inkHost") { isTransitive = false }
dependencies { inkHost(variantOf(libs.ink.nativeloader.jvm) { artifactType("jar") }) }

val extractInkHost = tasks.register<Sync>("extractInkHost") {
    from({ inkHost.map { zipTree(it) } }) {
        include("linux-x86_64/libink.so")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("ink-host"))
}

tasks.withType<Test>().configureEach {
    dependsOn(extractInkHost)
    systemProperty("java.library.path", layout.buildDirectory.dir("ink-host").get().asFile.path)
}
