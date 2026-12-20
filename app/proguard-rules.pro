# R8 keep rules for the release build.
#
# The app parses JSON with org.json by hand, so its own models need nothing kept.
# What does need keeping is the third-party code that looks classes up by name at
# runtime: Amplify (reflection over its plugin and category registries), the AWS
# signer it drags in, and kotlinx.serialization's generated serializers, which
# supabase-kt uses to read auth sessions.

# Annotations and generic signatures: serializers and Amplify both read them.
-keepattributes *Annotation*,InnerClasses,Signature,EnclosingMethod

# --- Amplify (face liveness + Cognito auth) --------------------------------
# Amplify builds its plugin list from class names found at runtime.
-keep class com.amplifyframework.** { *; }
-keep interface com.amplifyframework.** { *; }
-dontwarn com.amplifyframework.**

# --- AWS SDK used by Amplify ----------------------------------------------
# Amplify 2.x pulls the Kotlin AWS SDK, not the old com.amazonaws Android SDK:
# the classes live under aws.sdk.kotlin.* and aws.smithy.kotlin.*. Neither jar
# ships consumer rules, and Amplify reaches its signer through them, so keep
# both. This is broad on purpose; narrow it once a release build has been
# smoke-tested on a device.
-keep class aws.sdk.kotlin.** { *; }
-keep class aws.smithy.kotlin.** { *; }
-dontwarn aws.sdk.kotlin.**
-dontwarn aws.smithy.kotlin.**
-dontwarn org.apache.commons.codec.**
-dontwarn org.apache.http.**

# --- kotlinx.serialization (supabase-kt auth models) ----------------------
# Consumer rules ship with the runtime; these cover the serializer lookup that
# still goes through the companion object and the generated `serializer()` method.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class ** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**

# --- Ktor / OkHttp --------------------------------------------------------
# Optional engines and TLS providers the client probes for but the app never uses.
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn kotlinx.coroutines.debug.**

# --- ML Kit / Play services ----------------------------------------------
# Both ship consumer rules; this keeps their entry points from being renamed.
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
