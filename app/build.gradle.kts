import java.security.KeyStore
import java.security.MessageDigest
import java.util.HexFormat

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
    ?: (project.findProperty("ANDROID_KEYSTORE_PATH") as String?)
val releaseKeystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
    ?: (project.findProperty("ANDROID_KEYSTORE_PASSWORD") as String?)
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
    ?: (project.findProperty("ANDROID_KEY_ALIAS") as String?)
val releaseKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
    ?: (project.findProperty("ANDROID_KEY_PASSWORD") as String?)
val requireReleaseSigning = (System.getenv("REQUIRE_RELEASE_SIGNING")
    ?: (project.findProperty("requireReleaseSigning") as String?))
    .equals("true", ignoreCase = true)
val allowUnsignedReleaseQa = providers.gradleProperty("unsignedReleaseQa").map { it == "true" }.orElse(false)
val sideBySidePreview = providers.gradleProperty("sideBySidePreview").map { it.toBoolean() }.orElse(false)
val hasReleaseSigning = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

if (requireReleaseSigning && !hasReleaseSigning) {
    throw GradleException(
        "Release signing is required (REQUIRE_RELEASE_SIGNING=true), but ANDROID_KEYSTORE_PATH, " +
            "ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, or ANDROID_KEY_PASSWORD is missing.",
    )
}

android {
    namespace = "ascendancy.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.goldenunicorn24.republicascendancy"
        minSdk = 26
        targetSdk = 35
        versionCode = 33
        versionName = "1.3.2"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                val ksFile = file(releaseKeystorePath!!)
                if (!ksFile.isFile) {
                    throw GradleException("SIGNING BLOCKED: configured release keystore is unavailable.")
                }
                storeType = "PKCS12"
                storeFile = ksFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (sideBySidePreview.get()) {
                // Own id per preview version: each test build has a fresh signature and must not collide with an older preview.
                applicationIdSuffix = ".preview132"
                manifestPlaceholders["appLabel"] = "Republic Ascendancy 1.3.2"
            }
        }
        getByName("release") {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    // Steps that run on the test host and on a device alike.
    sourceSets {
        getByName("test").java.srcDir("src/sharedTest/kotlin")
        getByName("androidTest").java.srcDir("src/sharedTest/kotlin")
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
                System.getProperty("ownParts")?.let { test.systemProperty("ownParts", it) }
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
}

val verifyReleaseIdentity by tasks.registering {
    group = "verification"
    description = "Verifies immutable applicationId, monotonic versionCode, and versionName against config/release-identity.json."
    val identityFile = rootProject.file("config/release-identity.json")
    val appId = android.defaultConfig.applicationId
    val vCode = android.defaultConfig.versionCode
    val vName = android.defaultConfig.versionName
    doLast {
        if (!identityFile.isFile) {
            throw GradleException("Missing permanent release identity contract: ${identityFile.absolutePath}")
        }
        val text = identityFile.readText()
        val expectedAppId = Regex("\"applicationId\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            ?: throw GradleException("applicationId missing in config/release-identity.json")
        val minCode = Regex("\"minVersionCode\"\\s*:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toInt()
            ?: throw GradleException("minVersionCode missing in config/release-identity.json")
        val versionRegex = Regex("^\\d+\\.\\d+\\.\\d+(\\.\\d+)?(-[a-zA-Z0-9.]+)?$")

        if (appId != expectedAppId) {
            throw GradleException("IMMUTABLE IDENTITY VIOLATION: applicationId='${appId}' != expected='${expectedAppId}'")
        }
        if (vCode == null || vCode < minCode) {
            throw GradleException("MONOTONIC VERSION VIOLATION: versionCode=${vCode} < minVersionCode=${minCode}")
        }
        if (vName.isNullOrBlank() || !versionRegex.matches(vName)) {
            throw GradleException("INVALID VERSION NAME: versionName='${vName}' does not match release format")
        }
        logger.lifecycle("verifyReleaseIdentity OK: applicationId=$appId versionCode=$vCode versionName=$vName")
    }
}

tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach {
    dependsOn(verifyReleaseIdentity)
}

val checkReleasePackaging by tasks.registering {
    doLast {
        if (!requireReleaseSigning && !allowUnsignedReleaseQa.get()) {
            throw GradleException("SIGNING BLOCKED: Use scripts/build_private_release.py or explicitly request unsigned QA.")
        }
        if (allowUnsignedReleaseQa.get() && hasReleaseSigning) {
            throw GradleException("Remove release signing credentials before packaging unsigned QA.")
        }
        if (hasReleaseSigning) {
            val identity = rootProject.file("config/release-identity.json").readText()
            val expected = Regex("\"signingCertificateSha256\"\\s*:\\s*\"([a-f0-9]{64})\"")
                .find(identity)?.groupValues?.get(1)
            val certificate = try {
                val store = KeyStore.getInstance("PKCS12")
                file(releaseKeystorePath!!).inputStream().use { store.load(it, releaseKeystorePassword!!.toCharArray()) }
                check(store.isKeyEntry(releaseKeyAlias))
                checkNotNull(store.getCertificate(releaseKeyAlias))
            } catch (_: Exception) {
                throw GradleException("SIGNING BLOCKED: the configured signing certificate could not be loaded.")
            }
            val fingerprint = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(certificate.encoded),
            )
            if (fingerprint != expected) {
                throw GradleException("SIGNING BLOCKED: configured certificate differs from the release identity.")
            }
        }
    }
}

tasks.matching { it.name == "packageRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(checkReleasePackaging)
}

val pullEmulatorDesignScreenshots by tasks.registering {
    doLast {
        val outDir = rootProject.file("build/emulator-qa/design-qa")
        outDir.mkdirs()
        val sdkDir = android.sdkDirectory
        val adb = file("$sdkDir/platform-tools/adb").takeIf { it.exists() }?.absolutePath ?: "adb"
        val proc = ProcessBuilder(
            adb, "pull",
            "/data/local/tmp/design-qa/.",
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
