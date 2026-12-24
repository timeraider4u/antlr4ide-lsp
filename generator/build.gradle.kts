plugins {
    id("antlr4ide.java-module")
    application
}

description = "Writes a language pack from ANTLR 4 grammars and a config file"

dependencies {
    implementation(project(":pack-api"))
    implementation(libs.antlr.tool)
    implementation(libs.stringtemplate)
    implementation(libs.gson)
}

application {
    mainClass = "io.github.antlr4ide.lsp.generator.Main"
    applicationName = "antlr4ide-lsp-generator"
}

// The scaffolded build file names these versions.
val versions = mapOf("version" to project.version.toString(), "antlrVersion" to libs.versions.antlr.get())
tasks.processResources {
    inputs.properties(versions)
    filesMatching("**/generator.properties") {
        expand(versions)
    }
}
