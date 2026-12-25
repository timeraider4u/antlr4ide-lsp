plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.pack")
}

description = "Language pack for Linux kernel Kbuild files (Makefile syntax). Belongs to kefax; not published."

group = "at.jku.weiner.kefax"
// Not an antlr4ide-lsp artifact: keep the kefax name (decision 9).
base.archivesName = project.name
