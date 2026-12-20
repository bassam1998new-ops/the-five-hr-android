import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}
// Staging configuration is injected, never defaulted to another project.
fun quotedEnv(name: String): String =
    "\"" + (providers.environmentVariable(name).orNull ?: "").replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

// Release signing comes from keystore.properties at the repo root (git-ignored) or
// from FIVEHR_KEYSTORE_FILE / _PASSWORD / _KEY_ALIAS / _KEY_PASSWORD. When any of
// them is missing, debug builds are unaffected and release stays unsigned.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}
fun signingValue(property: String, env: String): String? =
    (keystoreProperties.getProperty(property) ?: providers.environmentVariable(env).orNull)
        ?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "FIVEHR_KEYSTORE_FILE")
val releaseStorePassword = signingValue("storePassword", "FIVEHR_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "FIVEHR_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "FIVEHR_KEY_PASSWORD")
val hasReleaseSigning = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
    .all { it != null }

android {
    namespace = "space.thefive.hr"
    compileSdk = 36
    defaultConfig {
        applicationId = "space.thefive.hr"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "FIVEHR_API_BASE_URL", quotedEnv("FIVEHR_API_BASE_URL"))
        buildConfigField("String", "FIVEHR_SUPABASE_URL", quotedEnv("FIVEHR_SUPABASE_URL"))
        buildConfigField("String", "FIVEHR_SUPABASE_ANON_KEY", quotedEnv("FIVEHR_SUPABASE_ANON_KEY"))
        buildConfigField("boolean", "LOCAL_PREVIEW", "false")
        // One switch for first-party error reporting. Off is a supported build: the app
        // works exactly the same and nothing is recorded or sent.
        buildConfigField("boolean", "FIVEHR_TELEMETRY_ENABLED",
            (providers.environmentVariable("FIVEHR_TELEMETRY_ENABLED").orNull ?: "true")
                .trim().lowercase().let { it == "true" || it == "1" }.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("robolectric.graphicsMode", "NATIVE") }
        }
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        debug {
            // Existing offline UI tests may explicitly opt in; never enabled by default.
            buildConfigField("boolean", "LOCAL_PREVIEW",
                (providers.gradleProperty("fivehrLocalPreview").orNull == "true").toString())
        }
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // The face-liveness SDK uses java.time on API levels below 26's library set.
        isCoreLibraryDesugaringEnabled = true
    }
}
dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("io.github.jan-tennert.supabase:auth-kt:3.2.2")
    implementation("io.ktor:ktor-client-okhttp:3.2.0")
    testImplementation("junit:junit:4.13.2")
    // Real org.json on the unit-test classpath so parsers can be tested without a device.
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    implementation("com.amplifyframework.ui:liveness:1.13.0")
    implementation("com.amplifyframework:aws-auth-cognito:2.29.0")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("androidx.camera:camera-core:1.7.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // Push: FCM delivers; the Google Services plugin reads google-services.json at build time.
    implementation("com.google.firebase:firebase-messaging:24.1.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // JVM screenshots: Robolectric renders the real Compose screens in the unit test task,
    // so how they look does not depend on an emulator booting.
    testImplementation(platform("androidx.compose:compose-bom:2025.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.32.2")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.32.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
