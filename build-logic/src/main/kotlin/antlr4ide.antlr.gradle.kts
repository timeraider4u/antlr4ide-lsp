// For modules that generate parsers from .g4 files.
plugins {
    id("antlr4ide.java-module")
    antlr
}

val libs = the<org.gradle.accessors.dm.LibrariesForLibs>()

dependencies {
    antlr(libs.antlr.tool)
    implementation(libs.antlr.runtime)
}

// The antlr plugin puts the whole ANTLR tool on the api classpath. Packs need the runtime only.
configurations.api {
    setExtendsFrom(extendsFrom.filterNot { it.name == "antlr" })
}

tasks.withType<AntlrTask>().configureEach {
    arguments.addAll(listOf("-visitor", "-no-listener"))
}

