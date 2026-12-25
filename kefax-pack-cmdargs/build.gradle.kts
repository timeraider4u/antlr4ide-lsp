plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.pack")
}

description = "Language pack for the compiler command lines in kernel build .cmd files. Belongs to kefax; not published."

group = "at.jku.weiner.kefax"
// Not an antlr4ide-lsp artifact: keep the kefax name (decision 9).
base.archivesName = project.name
