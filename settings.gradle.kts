rootProject.name = "meadow-plugin"
include(":protocol")

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://oss.sonatype.org/content/repositories/snapshots/")
        mavenCentral()
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.jetbrains.rdgen") {
                useModule("com.jetbrains.rd:rd-gen:${requested.version}")
            }
        }
    }
}

// Lets Gradle download the Java toolchain the build asks for when none is found.
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
