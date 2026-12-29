// The generator runs only inside the Gradle plug-in io.github.antlr4ide.lsp, which starts its
// internal Main in a separate process (decision 15); it has no command line of its own to install.
plugins {
    id("antlr4ide.java-module")
}

description = "Writes a language pack from ANTLR 4 grammars and a config file"

dependencies {
    implementation(project(":pack-api"))
    implementation(libs.antlr.tool)
    implementation(libs.stringtemplate)
    implementation(libs.gson)
}

// A client project that the client command writes names these versions: the npm versions of our
// own extension, which Renovate keeps up to date, and of the shared client library.
val vscodePackage = rootProject.layout.projectDirectory.file("vscode/package.json").asFile
val clientPackage = rootProject.layout.projectDirectory.file("vscode-client/package.json").asFile

@Suppress("UNCHECKED_CAST")
fun npmPackage(file: File) = groovy.json.JsonSlurper().parse(file) as Map<String, Any>

// ${npm_types_node} in generator.properties stands for the version of @types/node.
fun placeholder(npmName: String) = "npm_" + npmName.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_')

val versions = buildMap {
    put("version", project.version.toString())
    val vscode = npmPackage(vscodePackage)
    @Suppress("UNCHECKED_CAST")
    val devDependencies = vscode["devDependencies"] as Map<String, String>
    for (name in listOf("@types/node", "@types/vscode", "@vscode/vsce", "esbuild", "typescript")) {
        put(placeholder(name), devDependencies.getValue(name))
    }
    @Suppress("UNCHECKED_CAST")
    put(placeholder("engine/vscode"), (vscode["engines"] as Map<String, String>).getValue("vscode"))
    put(placeholder("antlr4ide-lsp-vscode-client"), npmPackage(clientPackage)["version"] as String)
}
tasks.processResources {
    inputs.properties(versions)
    filesMatching("**/generator.properties") {
        expand(versions)
    }
}
