plugins {
    id("antlr4ide.java-module")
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

configurations.consumable("serverDistElements") {
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named("antlr4ide-server"))
    }
    outgoing.artifact(serverDist.map { it.destinationDir }) {
        builtBy(serverDist)
    }
}

tasks.test {
    // ServerProcessTest starts the real server from these jars.
    dependsOn(serverDist)
    systemProperty("antlr4ide.serverDist", layout.buildDirectory.dir("server").get().asFile.absolutePath)
}
