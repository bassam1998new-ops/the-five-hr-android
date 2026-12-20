import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

// One place owns the build number: version.properties at the repo root.
// The environment can override it for a one-off build; nothing is hardcoded here.
val versionFile = rootProject.file("version.properties")
val versionProperties = Properties().apply {
    if (versionFile.exists()) versionFile.inputStream().use { load(it) }
}
val buildVersionCode = (providers.environmentVariable("FIVEHR_VERSION_CODE").orNull
    ?: versionProperties.getProperty("versionCode"))
    ?.trim()?.toIntOrNull()
    ?: error("version.properties needs a numeric versionCode (or set FIVEHR_VERSION_CODE)")
val buildVersionName = (providers.environmentVariable("FIVEHR_VERSION_NAME").orNull
    ?: versionProperties.getProperty("versionName"))
    ?.trim()?.takeIf { it.isNotEmpty() }
    ?: error("version.properties needs a versionName (or set FIVEHR_VERSION_NAME)")

// Release signing comes from keystore.properties at the repo root (git-ignored) or
// from FIVEHR_KEYSTORE_FILE / _PASSWORD / _KEY_ALIAS / _KEY_PASSWORD. Debug builds
// never need it; a release build refuses to run without it.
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
        // The production package is the default; the staging flavor overrides it.
        applicationId = "space.thefive.hr"
        minSdk = 26
        targetSdk = 36
        versionCode = buildVersionCode
        versionName = buildVersionName
        buildConfigField("boolean", "LOCAL_PREVIEW", "false")
        // One switch for first-party error reporting. Off is a supported build: the app
        // works exactly the same and nothing is recorded or sent.
        buildConfigField("boolean", "FIVEHR_TELEMETRY_ENABLED",
            (providers.environmentVariable("FIVEHR_TELEMETRY_ENABLED").orNull ?: "true")
                .trim().lowercase().let { it == "true" || it == "1" }.toString())
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // Two environments, two packages. A staging build can sit on the same phone as the
    // production one, and installing one can never replace the other.
    flavorDimensions += "environment"
    productFlavors {
        create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            buildConfigField("String", "FIVEHR_API_BASE_URL", "\"https://staging.thefive.space\"")
            buildConfigField("String", "FIVEHR_API_HOST", "\"staging.thefive.space\"")
            buildConfigField("String", "FIVEHR_AUTH_HOST", "\"supabase-staging.preview.thefive.space\"")
            buildConfigField("boolean", "FIVEHR_STAGING_BUILD", "true")
        }
        create("production") {
            dimension = "environment"
            buildConfigField("String", "FIVEHR_API_BASE_URL", "\"https://hr.thefive.space\"")
            buildConfigField("String", "FIVEHR_API_HOST", "\"hr.thefive.space\"")
            buildConfigField("String", "FIVEHR_AUTH_HOST", "\"voszttqkdosyqqdfgvnu.supabase.co\"")
            buildConfigField("boolean", "FIVEHR_STAGING_BUILD", "false")
        }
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
                // storeType is deliberately unset: keytool has produced PKCS12 by default since
                // JDK 9, and leaving it unset lets the signer detect the file. Never force JKS
                // here - a PKCS12 keystore fails to open when JKS is named explicitly.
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
            // Play ships the shrunk bundle; keep rules live in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // The face-liveness SDK uses java.time on API levels below 26's library set.
        isCoreLibraryDesugaringEnabled = true
    }
}

// A release artifact that is not signed is not a release artifact: Play rejects it, and a
// debug-signed upload is worse. Fail here rather than publish something unusable.
tasks.matching { task ->
    (task.name.startsWith("bundle") || task.name.startsWith("assemble")) && task.name.contains("Release")
}.configureEach {
    doFirst {
        check(hasReleaseSigning) {
            "Release signing is not configured. Add keystore.properties or the FIVEHR_KEYSTORE_* " +
                "environment variables; see docs/RELEASE-SIGNING.md."
        }
    }
}

// The only supported way to raise the build number, so it never drifts from what Play has.
tasks.register("bumpVersion") {
    group = "release"
    description = "Raise versionCode in version.properties by one (and versionName when -PversionName is given)."
    doLast {
        val next = buildVersionCode + 1
        val nextName = providers.gradleProperty("versionName").orNull?.trim()?.takeIf { it.isNotEmpty() }
            ?: buildVersionName
        versionProperties.setProperty("versionCode", next.toString())
        versionProperties.setProperty("versionName", nextName)
        versionFile.outputStream().use {
            versionProperties.store(it, "The one place the Android build number lives.")
        }
        logger.lifecycle("versionCode $buildVersionCode -> $next, versionName $buildVersionName -> $nextName")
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
