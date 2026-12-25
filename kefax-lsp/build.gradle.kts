// The kefax language server: one pack per folder of src/main/antlr (dotconfig, kbuild, cmdargs),
// built by the plug-in io.github.antlr4ide.language into one runnable jar.
//   ./gradlew :kefax-lsp:assemble   then: java -jar kefax-lsp/build/libs/kefax-lsp-server.jar
plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.language")
}

description = "The kefax language server: the core and the kernel packs in one jar. Belongs to kefax; not published."

group = "at.jku.weiner.kefax"
// Not an antlr4ide-lsp artifact: keep the kefax name (decision 9).
base.archivesName = project.name
