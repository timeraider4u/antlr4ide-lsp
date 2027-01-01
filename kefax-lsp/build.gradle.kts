// The kefax language server: the languages dotconfig, kbuild and cmdargs, built by the plug-in
// io.github.antlr4ide.lsp into one runnable jar.
//   ./gradlew :kefax-lsp:assemble   then: java -jar kefax-lsp/build/libs/kefax-lsp-server.jar
plugins {
    id("antlr4ide.java-module")
    id("io.github.antlr4ide.lsp")
}

description = "The kefax language server: the core and the kernel packs in one jar. Belongs to kefax; not published."

group = "at.jku.weiner.kefax"
// Not an antlr4ide-lsp artifact: keep the kefax name (decision 9).
base.archivesName = project.name

antlr4ide {
    languages {
        register("dotconfig") {
            grammar = file("src/main/antlr/dotconfig/DotconfigParser.g4")
            filePatterns = listOf(".config", ".config.old", "defconfig", "*_defconfig", "config-[0-9]*")
            openCompletionAfter = listOf("=")
        }
        register("kbuild") {
            grammar = file("src/main/antlr/kbuild/KbuildParser.g4")
            filePatterns = listOf("Kbuild", "*.kbuild")
        }
        register("cmdargs") {
            grammar = file("src/main/antlr/cmdargs/CmdArgsParser.g4")
            filePatterns = listOf("*.cmd")
        }
    }
}
