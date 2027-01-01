// A build test for the plug-in io.github.antlr4ide.lsp: two languages, built as a consumer builds
// them. calc's grammar sets no package, so the pack is in the group plus the language id
// (com.example.plugintest.calc); greet's grammar sets org.example.greet in its @header.
// Not published.
plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.lsp")
}

description = "A build of the plug-in io.github.antlr4ide.lsp with two packs, as its test"

group = "com.example.plugintest"
base.archivesName = project.name

// The VS Code client too: assemble puts the extension together in build/antlr4ide/vscode/extension
// and packages it as build/distributions/plugin-test-<version>.vsix, which CI installs in VS Code.
antlr4ide {
    languages {
        register("calc") {
            grammar = file("src/main/antlr/calc/Calc.g4")
            filePatterns = listOf("*.calc")
        }
        register("greet") {
            grammar = file("src/main/antlr/greet/Greet.g4")
            filePatterns = listOf("*.greet")
        }
    }
    clients = listOf("vscode")
}
