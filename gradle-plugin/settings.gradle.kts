// The Gradle plug-in io.github.antlr4ide.lsp: a build of its own, because this repository's projects
// apply it while their build is being configured. Its code checks come from build-logic.
pluginManagement {
    includeBuild("../build-logic")
}

plugins {
    // Downloads the Java 25 toolchain when none is installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "gradle-plugin"
