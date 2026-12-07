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
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal sideloaded app: sign release with the debug key unless a real one is set up.
            signingConfig = signingConfigs.getByName("debug")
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
