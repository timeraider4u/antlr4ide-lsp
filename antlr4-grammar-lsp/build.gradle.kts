// The language server for ANTLR 4 grammar files (.g4): one language, antlr4, built by the plug-in
// io.github.antlr4ide.lsp. The grammar comes unchanged from grammars-v4 and sets no package, so the
// pack is in io.github.antlr4ide.antlr4, the group plus the language id.
//   ./gradlew :antlr4-grammar-lsp:assemble   then: java -jar antlr4-grammar-lsp/build/libs/antlr4-grammar-lsp-server.jar
plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.lsp")
}

description = "The language server for ANTLR 4 grammar files (.g4)"

// A finished language server: no antlr4ide-lsp- prefix (decision 8).
base.archivesName = project.name

antlr4ide {
    languages {
        register("antlr4") {
            grammar = file("src/main/antlr/antlr4/ANTLRv4Parser.g4")
            filePatterns = listOf("*.g4")
        }
    }
}
