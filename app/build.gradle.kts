plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.petouha.xilek"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        applicationId = "com.petouha.xilek"
        minSdk = 31
        targetSdk = 36
        // Android refuses to install an older version: the build number only goes up.
        // The offset clears the builds made before this repository, which had reached 17.
        versionCode = 100 + (System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 0)
        versionName = "0.1"
    }
    // Every GitHub build has the same signature: changing it would mean uninstalling the app, and
    // losing its data. The key is a repository secret. Without it, the APK gets the debug key.
    val keystore = System.getenv("XILEK_KEYSTORE")
    signingConfigs {
        create("stable") {
            storeFile = keystore?.let(::file)
            // The password protects nothing without the file. As a secret, GitHub would mask the word
            // "android" everywhere in the logs.
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (keystore != null) "stable" else "debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

composeCompiler {
    // Only useful to translate the traces of an APK with hidden names, which ours is not: almost
    // two minutes per build for nothing.
    includeComposeMappingFile = false
}

dependencies {
    implementation(project(":design"))
    implementation(project(":money"))
    implementation(libs.activity.compose)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
}
