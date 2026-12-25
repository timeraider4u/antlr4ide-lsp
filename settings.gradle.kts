pluginManagement {
    includeBuild("build-logic")
    // The Gradle plug-in io.github.antlr4ide.pack, which this repository's packs are built with.
    includeBuild("gradle-plugin")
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
// The kefax language server, the product built from those packs.
include("kefax-lsp")

// The plug-in adds the published antlr4ide-lsp artifacts to a pack's build. Here they are this
// build's own projects.
gradle.lifecycle.beforeProject {
    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            for (module in listOf("pack-api", "core", "testkit", "generator")) {
                substitute(module("io.github.antlr4ide:antlr4ide-lsp-$module")).using(project(":$module"))
            }
        }
    }
}
