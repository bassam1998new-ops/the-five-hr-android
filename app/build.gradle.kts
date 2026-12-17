plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Staging configuration is injected, never defaulted to another project.
fun quotedEnv(name: String): String =
    "\"" + (providers.environmentVariable(name).orNull ?: "").replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

android {
    namespace = "space.thefive.hr.foundation"
    compileSdk = 36
    defaultConfig {
        applicationId = "space.thefive.hr.foundation"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "FIVEHR_API_BASE_URL", quotedEnv("FIVEHR_API_BASE_URL"))
        buildConfigField("String", "FIVEHR_SUPABASE_URL", quotedEnv("FIVEHR_SUPABASE_URL"))
        buildConfigField("String", "FIVEHR_SUPABASE_ANON_KEY", quotedEnv("FIVEHR_SUPABASE_ANON_KEY"))
        buildConfigField("boolean", "LOCAL_PREVIEW", "false")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures { compose = true; buildConfig = true }
    buildTypes {
        debug {
            // Existing offline UI tests may explicitly opt in; never enabled by default.
            buildConfigField("boolean", "LOCAL_PREVIEW",
                (providers.gradleProperty("fivehrLocalPreview").orNull == "true").toString())
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("io.github.jan-tennert.supabase:auth-kt:3.2.2")
    implementation("io.ktor:ktor-client-okhttp:3.2.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
