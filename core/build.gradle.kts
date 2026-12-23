plugins {
    // For the test grammars of the completion engine; core itself has no grammar.
    id("antlr4ide.antlr")
}

description = "Language server for ANTLR 4 grammars: protocol, documents, common features"

dependencies {
    api(project(":pack-api"))
    api(libs.lsp4j)
}

val mainClassName = "io.github.antlr4ide.lsp.core.ServerLauncher"

tasks.jar {
    manifest {
        attributes(
            "Main-Class" to mainClassName,
            "Implementation-Title" to base.archivesName.get(),
            "Implementation-Version" to project.version.toString(),
        )
    }
}

// The runnable server: this jar and every runtime jar in one folder, started with
// java -cp "<folder>/*" io.github.antlr4ide.lsp.core.ServerLauncher. Pack jars dropped
// into the same folder are found through ServiceLoader.
val serverDist = tasks.register<Sync>("serverDist") {
    description = "Collects the server jars into build/server."
    group = "distribution"
    from(tasks.jar)
    from(configurations.runtimeClasspath)
    into(layout.buildDirectory.dir("server"))
}

tasks.test {
    // ServerProcessTest starts the real server from these jars.
    dependsOn(serverDist)
    systemProperty("antlr4ide.serverDist", layout.buildDirectory.dir("server").get().asFile.absolutePath)
    // The server process gets the JaCoCo agent too, so the code it runs counts as covered.
    val coverage = extensions.getByType<JacocoTaskExtension>()
    jvmArgumentProviders.add(CommandLineArgumentProvider {
        if (coverage.isEnabled) listOf("-Dantlr4ide.serverJvmArgs=${coverage.asJvmArg}") else listOf()
    })
}

// The test grammars come from antlr4-c3 and grammars-v4 unchanged, without @header.
tasks.generateTestGrammarSource {
    arguments.addAll(listOf("-package", "io.github.antlr4ide.lsp.core.completion"))
}
