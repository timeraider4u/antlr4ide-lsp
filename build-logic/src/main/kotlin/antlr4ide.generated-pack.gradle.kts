// For this repository's packs: writes <Name>PackBase from the grammars and the config file in
// src/main/antlr on every build. Temporary: the Gradle plug-in of phase 4 replaces it.
plugins {
    id("antlr4ide.antlr")
}

val antlr4ideGenerator = configurations.create("antlr4ideGenerator") {
    isCanBeConsumed = false
}

dependencies {
    antlr4ideGenerator(project(":generator"))
}

val grammarDir = layout.projectDirectory.dir("src/main/antlr")
val packBaseDir = layout.buildDirectory.dir("generated-src/antlr4ide/main")
// A package given to ANTLR with -package (when the grammar has no @header) goes to the generator too.
val antlrArguments = tasks.named<AntlrTask>("generateGrammarSource").map { it.arguments }

val generatePackBase = tasks.register<JavaExec>("generatePackBase") {
    description = "Writes the pack's base class from its grammars and config file."
    group = "build"
    classpath = antlr4ideGenerator
    mainClass = "io.github.antlr4ide.lsp.generator.Main"
    val grammars = fileTree(grammarDir) { include("*.g4") }
    inputs.dir(grammarDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("grammars")
    inputs.property("antlrArguments", antlrArguments)
    outputs.dir(packBaseDir)
    // Files of an earlier id or package would still be compiled.
    val outDir = packBaseDir
    doFirst { outDir.get().asFile.deleteRecursively() }
    argumentProviders.add(CommandLineArgumentProvider {
        val arguments = antlrArguments.get()
        val packageIndex = arguments.indexOf("-package")
        val packageArguments =
            if (packageIndex >= 0) listOf("--package", arguments[packageIndex + 1]) else listOf()
        listOf("generate", "--out", packBaseDir.get().asFile.path) +
            packageArguments +
            grammars.files.sorted().map { it.path }
    })
}

sourceSets.named("main") {
    java.srcDir(generatePackBase)
}
