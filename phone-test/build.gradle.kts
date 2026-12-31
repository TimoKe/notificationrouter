plugins {
    // AGP 9 compiles Kotlin itself, so there is no separate Kotlin plugin.
    id("com.android.application") version "9.4.0"
}

android {
    namespace = "io.github.timoke.phonetest"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.timoke.phonetest"
        minSdk = 36
        // Android 17 applies stricter background audio rules to apps that target 37.
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
}
