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
        versionName = "0.2"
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

// For scripts/preview.sh, which runs the app in a window of the computer. A normal build has none of this.
if (providers.gradleProperty("simulator").isPresent) {
    val robolectric = "4.18.1"
    android {
        testOptions.unitTests.isIncludeAndroidResources = true
        sourceSets.getByName("test") {
            kotlin.directories.add("src/simulator/kotlin")
            resources.directories.add("src/simulator/resources")
        }
    }
    dependencies {
        testImplementation("org.robolectric:robolectric:$robolectric")
        testImplementation("org.robolectric:simulator:$robolectric")
    }
    // Written to a file for java to read: started from here, the app would keep Gradle in memory with it.
    tasks.register("simulatorArguments") {
        val resources = files(tasks.named("packageDebugUnitTestForUnitTest"))
        val classpath = files(tasks.named<Test>("testDebugUnitTest").map { it.classpath })
        val arguments = layout.buildDirectory.file("simulator.args")
        inputs.files(resources, classpath)
        outputs.file(arguments)
        doLast {
            val apk = resources.asFileTree.first { it.name.endsWith(".ap_") }
            arguments.get().asFile.writeText(
                """
                -cp "${classpath.asPath}"
                -Drobolectric.createActivityContexts=true
                -Drobolectric.useEmbeddedViewRoot=true
                -Drobolectric.windowManager.useRequestedSize=true
                -Drobolectric.bindRealServices=true
                -Drobolectric.installDefaultUncaughtExceptionHandler=true
                org.robolectric.simulator.SimulatorMain "$apk"
                """.trimIndent(),
            )
        }
    }
}
