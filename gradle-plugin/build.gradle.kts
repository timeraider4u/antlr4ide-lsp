import java.util.Properties

// The Gradle plug-in for language packs. It only configures builds: the generator, ANTLR and the
// pack's dependencies are resolved by the build that applies it, at the plug-in's own version.
plugins {
    `java-gradle-plugin`
    id("antlr4ide.code-checks")
}

val repositoryProperties = Properties().apply {
    file("../gradle.properties").reader().use { load(it) }
}

group = "io.github.antlr4ide"
version = repositoryProperties.getProperty("version")
base.archivesName = "antlr4ide-lsp-gradle-plugin"
description = "Gradle plug-in that builds an antlr4ide-lsp language pack from ANTLR 4 grammars"

gradlePlugin {
    plugins {
        create("pack") {
            id = "io.github.antlr4ide.pack"
            implementationClass = "io.github.antlr4ide.lsp.gradle.PackPlugin"
            displayName = "antlr4ide-lsp language pack"
            description = project.description
        }
        create("language") {
            id = "io.github.antlr4ide.language"
            implementationClass = "io.github.antlr4ide.lsp.gradle.LanguagePlugin"
            displayName = "antlr4ide-lsp language server"
            description = "Builds an antlr4ide-lsp language server, one pack per folder of ANTLR 4 grammars"
        }
    }
}

java {
    // Compiled with Java 25 for Error Prone, but for Java 17: the plug-in runs in Gradle's own JVM,
    // and any Java 17 or newer starts a build.
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

checkstyle {
    configDirectory = layout.projectDirectory.dir("../config/checkstyle")
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// The versions the plug-in adds to a pack's build: its own, for the antlr4ide-lsp artifacts, and
// ANTLR's.
val versions = mapOf("version" to project.version.toString(), "antlrVersion" to libs.versions.antlr.get())
tasks.processResources {
    inputs.properties(versions)
    filesMatching("**/plugin.properties") {
        expand(versions)
    }
}
