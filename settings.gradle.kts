pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        // Diode's versions are used here too: two lists would end up drifting apart.
        create("libs") {
            from(files("../diode/gradle/libs.versions.toml"))
            plugin("kotlin-serialization", "org.jetbrains.kotlin.plugin.serialization").versionRef("kotlin")
            library("serialization-json", "org.jetbrains.kotlinx", "kotlinx-serialization-json").version("1.10.0")
        }
    }
}

rootProject.name = "xilek"
include(":app")
include(":design")
include(":money")
// Diode is cloned next to this repository, on a computer as in CI.
project(":design").projectDir = file("../diode/design")
project(":money").projectDir = file("../diode/money")
