plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.pack")
}

description = "Language pack for ANTLR 4 grammar files (.g4)"

// The grammar comes unchanged from grammars-v4 (antlr/antlr4), so the package is set here.
antlr4ide {
    packageName = "io.github.antlr4ide.lsp.pack.antlr4"
}
