pluginManagement {
    includeBuild("build-logic")
    // The Gradle plug-in io.github.antlr4ide.lsp, which this repository's language servers are built with.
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

include("pack-api", "core", "testkit", "generator", "vscode", "antlr4-grammar-lsp")

// The kefax language server with the kernel packs: it belongs to kefax and moves there in phase 9.
include("kefax-lsp")

// A build test for the plug-in: two packs, one with a package in its grammar and one without.
include("plugin-test")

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
