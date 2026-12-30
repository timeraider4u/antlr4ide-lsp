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
        // Node, which build.gradle.kts downloads to bundle the VS Code extension. Declared here, as
        // a repository of the project would replace these.
        ivy {
            name = "Node.js"
            setUrl("https://nodejs.org/dist/")
            patternLayout {
                artifact("v[revision]/[artifact](-v[revision]-[classifier]).[ext]")
            }
            metadataSources {
                artifact()
            }
            content {
                includeModule("org.nodejs", "node")
            }
        }
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "gradle-plugin"
