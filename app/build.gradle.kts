import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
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
        // One switch for observability. Off is a supported build: the app
        // works exactly the same and nothing is recorded or sent.
        buildConfigField("boolean", "FIVEHR_TELEMETRY_ENABLED",
            (providers.environmentVariable("FIVEHR_TELEMETRY_ENABLED").orNull ?: "true")
                .trim().lowercase().let { it == "true" || it == "1" }.toString())
        fun escapeBuildConfigString(raw: String): String =
            raw.replace("\\", "\\\\").replace("\"", "\\\"")
        val sentryDsn = (providers.environmentVariable("FIVEHR_SENTRY_DSN").orNull ?: "").trim()
        val postHogApiKey = (providers.environmentVariable("FIVEHR_POSTHOG_API_KEY").orNull ?: "").trim()
        val proguardUuid = (providers.environmentVariable("FIVEHR_PROGUARD_UUID").orNull ?: "").trim()
        buildConfigField("String", "FIVEHR_SENTRY_DSN", "\"${escapeBuildConfigString(sentryDsn)}\"")
        buildConfigField("String", "FIVEHR_POSTHOG_API_KEY", "\"${escapeBuildConfigString(postHogApiKey)}\"")
        buildConfigField("String", "FIVEHR_PROGUARD_UUID", "\"${escapeBuildConfigString(proguardUuid)}\"")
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
            buildConfigField("String", "FIVEHR_API_V1_URL", "\"https://api.staging.thefive.space\"")
            buildConfigField("String", "FIVEHR_API_HOST", "\"staging.thefive.space\"")
            buildConfigField("String", "FIVEHR_AUTH_HOST", "\"supabase-staging.preview.thefive.space\"")
            buildConfigField("boolean", "FIVEHR_STAGING_BUILD", "true")
        }
        create("production") {
            dimension = "environment"
            buildConfigField("String", "FIVEHR_API_BASE_URL", "\"https://hr.thefive.space\"")
            buildConfigField("String", "FIVEHR_API_V1_URL", "\"https://api.thefive.space\"")
            buildConfigField("String", "FIVEHR_API_HOST", "\"hr.thefive.space\"")
            buildConfigField("String", "FIVEHR_AUTH_HOST", "\"voszttqkdosyqqdfgvnu.supabase.co\"")
            buildConfigField("boolean", "FIVEHR_STAGING_BUILD", "false")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    System.getProperty("robolectric.dependency.repo.url")
                        ?: "https://maven-central.storage-download.googleapis.com/maven2",
                )
                it.systemProperty(
                    "robolectric.dependency.repo.id",
                    System.getProperty("robolectric.dependency.repo.id") ?: "google-maven-central-mirror",
                )
            }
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
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // Auth, Networking & Serialization
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)

    // DI (Koin)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)

    // Local Settings Storage (DataStore Preferences; no Room in Slice 0)
    implementation(libs.androidx.datastore.preferences)

    // Navigation 3 & Lifecycle
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)

    // Hardware / Check-in / Push
    implementation(libs.amplify.ui.liveness)
    implementation(libs.amplify.aws.auth.cognito)
    implementation(libs.mlkit.barcode.scanning)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.play.services.location)
    // Push: FCM delivers; the Google Services plugin reads google-services.json at build time.
    implementation(libs.firebase.messaging)

    // Observability & Play In-App Updates
    implementation(libs.sentry.android)
    implementation(libs.posthog.android)
    implementation(libs.play.app.update.ktx)

    // AndroidX Core & Compose
    implementation(libs.androidx.core.ktx)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)

    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
    testImplementation(libs.koin.test)
    // JVM screenshots: Robolectric renders the real Compose screens in the unit test task,
    // so how they look does not depend on an emulator booting.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
