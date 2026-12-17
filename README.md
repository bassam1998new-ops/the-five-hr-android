# Native Android foundation

This is the isolated Kotlin + Jetpack Compose Android client. It has no backend connection, internet permission, account data, production configuration or release signing. The foundation screen is a development-only notice, not approved product UI. The application ID is provisional and must be reviewed before store preparation.

Run from WSL with JDK 17 and Android SDK 36:

    export ANDROID_HOME="$HOME/Android/Sdk"
    cd android
    export GRADLE_USER_HOME="$PWD/.gradle-user-home"
    ./gradlew --no-daemon --max-workers=4 assembleDebug testDebugUnitTest lintDebug

The private Gradle user home avoids importing workstation-wide Gradle init scripts and keeps writable caches isolated. Do not edit the shared Gradle configuration.

For instrumentation, build the test APK before starting an emulator when the PC is shared; use the Linux SDK adb by absolute path. Do not start a second heavy job or access production. The existing web application's DESIGN.md and staging behavior remain the design and functional authorities. This repo holds only the Android app. Its server API (`/api/mobile/v1`) lives in The-Five-Hr repo; change the API there first, then the app here.

The app uses Gradle 9.3.1, AGP 9.1.1 and built-in Kotlin with the Compose compiler plugin. API 36 matches the installed WSL SDK; minimum API 26 and the temporary ID are engineering defaults, not release decisions.
