plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}
android {
    namespace = "ascendancy.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.goldenunicorn24.republicascendancy"
        minSdk = 26
        targetSdk = 35
        versionCode = 19
        versionName = "0.4.3.1"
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
    testOptions {
        animationsDisabled = true
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all { test ->
                // The pages show large pictures now, and one process walks through all of them.
                test.maxHeapSize = "1536m"
                test.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; events("failed") }
                // Measured values of balance, tick time, save size and daily tasks belong into the log of the build.
                test.addTestOutputListener { _, event ->
                    if (listOf("BALANCE", "KRAFT", "TAKT", "BILDFOLGE", "BEDIENUNG", "SPEICHER").any { event.message.startsWith("$it |") }) print("MESSWERT | " + event.message) else if (event.message.startsWith("MESSWERT |")) print(event.message)
                }
                test.systemProperty("captureQa", System.getProperty("captureQa") ?: "false")
                test.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2",
                )
            }
        }
    }
}
kotlin { jvmToolchain(21) }
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:simulation"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.test:core-ktx:1.6.1")

    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

val pullEmulatorDesignScreenshots by tasks.registering {
    doLast {
        val outDir = rootProject.file("build/emulator-qa/design-qa")
        outDir.mkdirs()
        val sdkDir = android.sdkDirectory
        val adb = file("$sdkDir/platform-tools/adb").takeIf { it.exists() }?.absolutePath ?: "adb"
        val proc = ProcessBuilder(
            adb, "pull",
            "/sdcard/Android/data/com.goldenunicorn24.republicascendancy/files/design-qa/.",
            outDir.absolutePath
        ).redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        logger.lifecycle("pullEmulatorDesignScreenshots exit=$code output=$out")
    }
}
tasks.matching { it.name == "connectedDebugAndroidTest" }.configureEach {
    finalizedBy(pullEmulatorDesignScreenshots)
}
