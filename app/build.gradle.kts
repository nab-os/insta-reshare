plugins {
    alias(libs.plugins.android.application) // compiles Kotlin too (AGP 9 built-in Kotlin)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.nabos.reshare"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.nabos.reshare"
        minSdk = 29
        targetSdk = 36
        // The release workflow passes these from the git tag (v1.2.3 → 1.2.3) and the run number.
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1.0"
    }

    signingConfigs {
        // Release key from the environment (CI secrets). Obtainium only installs updates signed
        // with the same key, so every published APK must use it.
        System.getenv("RESHARE_KEYSTORE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("RESHARE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RESHARE_KEY_ALIAS")
                keyPassword = System.getenv("RESHARE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the release key (local builds), fall back to the debug key.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.coroutines.android)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    // android.jar's org.json is a stub in local unit tests; use the real one.
    testImplementation(libs.org.json)
}
