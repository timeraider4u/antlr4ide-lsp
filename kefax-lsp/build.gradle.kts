import java.util.zip.ZipFile

// The kefax language server: the core plus every kernel pack, as one runnable jar.
//   ./gradlew :kefax-lsp:assemble   then: java -jar kefax-lsp/build/libs/kefax-lsp-server.jar
// The packs stay projects of their own; this is the one place that says which ones kefax ships.
plugins {
    id("antlr4ide.java-module")
}

description = "The kefax language server: the core and the kernel packs in one jar. Belongs to kefax; not published."

group = "at.jku.weiner.kefax"
// Not an antlr4ide-lsp artifact: keep the kefax name (decision 9).
base.archivesName = project.name

// Every pack kefax-lsp serves. A pack added here is in the server.
val packs = listOf(":kefax-pack-dotconfig", ":kefax-pack-kbuild", ":kefax-pack-cmdargs")

dependencies {
    implementation(project(":core"))
    packs.forEach { implementation(project(it)) }
}

// Each pack jar lists its pack in META-INF/services; one jar needs one list with all of them.
val runtimeJars = configurations.runtimeClasspath
val mergeServices = tasks.register("mergeServices") {
    description = "Merges the META-INF/services files of the server's jars, so every pack is found."
    val jars = files(runtimeJars)
    val out = layout.buildDirectory.dir("merged-services")
    inputs.files(jars)
    outputs.dir(out)
    doLast {
        val merged = sortedMapOf<String, MutableSet<String>>()
        for (jar in jars.files.filter { it.isFile }) {
            ZipFile(jar).use { zip ->
                for (entry in zip.entries().asSequence()) {
                    if (entry.isDirectory || !entry.name.startsWith("META-INF/services/")) continue
                    val names = zip.getInputStream(entry).bufferedReader().readLines()
                        .map { it.substringBefore('#').trim() }
                        .filter { it.isNotEmpty() }
                    merged.getOrPut(entry.name) { linkedSetOf() } += names
                }
            }
        }
        val dir = out.get().asFile
        dir.deleteRecursively()
        for ((name, services) in merged) {
            dir.resolve(name).apply { parentFile.mkdirs() }.writeText(services.joinToString("\n", postfix = "\n"))
        }
    }
}

val serverJar = tasks.register<Jar>("serverJar") {
    description = "Builds the runnable kefax language server: the core and every pack in one jar."
    group = "build"
    archiveFileName = "kefax-lsp-server.jar"
    manifest.attributes("Main-Class" to "io.github.antlr4ide.lsp.core.ServerLauncher")
    from(mergeServices)
    from(runtimeJars.map { jars -> jars.map { zipTree(it) } }) {
        exclude("META-INF/services/**", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "module-info.class")
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.assemble {
    dependsOn(serverJar)
}

// The test loads the packs from the jar itself, as the server does.
tasks.test {
    inputs.file(serverJar.flatMap { it.archiveFile })
    systemProperty("kefax.serverJar", serverJar.get().archiveFile.get().asFile.path)
}
