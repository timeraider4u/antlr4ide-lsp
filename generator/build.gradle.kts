// The generator runs only inside the Gradle plug-in io.github.antlr4ide.lsp, which starts its
// internal Main in a separate process (decision 15); it has no command line of its own to install.
plugins {
    id("antlr4ide.java-module")
}

description = "Writes a language pack from ANTLR 4 grammars and a language's entry in the build file"

dependencies {
    implementation(project(":pack-api"))
    implementation(libs.antlr.tool)
    implementation(libs.stringtemplate)
    implementation(libs.gson)
}

// A generated VS Code extension needs the VS Code version that the shared client library needs.
val clientPackage = rootProject.layout.projectDirectory.file("vscode-client/package.json").asFile

@Suppress("UNCHECKED_CAST")
val clientEngines = (groovy.json.JsonSlurper().parse(clientPackage) as Map<String, Any>)["engines"] as Map<String, String>

val versions = mapOf("version" to project.version.toString(), "npm_engine_vscode" to clientEngines.getValue("vscode"))

tasks.processResources {
    inputs.properties(versions)
    filesMatching("**/generator.properties") {
        expand(versions)
    }
}
