plugins {
    id("com.android.library")
    kotlin("android")
    kotlin("plugin.serialization")
}
android {
    namespace = "ascendancy.data"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                test.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; events("failed") }
                // Measured values of balance, tick time, save size and daily tasks belong into the log of the build.
                test.addTestOutputListener { _, event ->
                    if (listOf("BALANCE", "KRAFT", "TAKT", "BILDFOLGE", "BEDIENUNG", "SPEICHER").any { event.message.startsWith("$it |") }) print("MESSWERT | " + event.message) else if (event.message.startsWith("MESSWERT |")) print(event.message)
                }
                test.systemProperty("showHoldout", System.getProperty("showHoldout") ?: "false")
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
    api(project(":core:model"))
    implementation(project(":core:simulation"))
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
