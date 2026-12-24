pluginManagement {
    includeBuild("build-logic")
}

plugins {
    // Downloads the Java 25 toolchain when none is installed.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "antlr4ide-lsp"

include("pack-api", "core", "testkit", "generator", "vscode", "pack-antlr4")

// Kernel packs: they belong to kefax and move there in phase 7.
include("kefax-pack-dotconfig", "kefax-pack-kbuild", "kefax-pack-cmdargs")
