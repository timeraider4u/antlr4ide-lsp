plugins {
    id("antlr4ide.generated-pack")
}

description = "Language pack for ANTLR 4 grammar files (.g4)"

dependencies {
    api(project(":pack-api"))
    testImplementation(project(":testkit"))
}

// The grammar comes unchanged from grammars-v4 (antlr/antlr4), so the package is set here.
tasks.generateGrammarSource {
    arguments.addAll(listOf("-package", "io.github.antlr4ide.lsp.pack.antlr4"))
}
