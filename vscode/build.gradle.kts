// The VS Code client is an npm project. Gradle only supplies the server jars:
//   ./gradlew :vscode:copyServer   then, in this folder: npm ci && npm run package
plugins {
    base
}

val server = configurations.dependencyScope("server")
val serverJars = configurations.resolvable("serverJars") {
    extendsFrom(server.get())
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
    }
}

// Every pack this extension supports. package.json names their languages: checkLanguages
// below fails the build when the two drift apart.
val packs = listOf(":antlr4-grammar-lsp", ":kefax-lsp")

dependencies {
    // The server and the packs, with their runtime dependencies.
    server(project(":core"))
    packs.forEach { server(project(it)) }
}

tasks.register<Sync>("copyServer") {
    description = "Copies the server and pack jars into vscode/server, where the extension starts them from."
    group = "build"
    from(serverJars)
    into(layout.projectDirectory.dir("server"))
}

// The languages in the packs' build files say which files they serve; package.json says it again
// in VS Code's terms (extensions, file names, patterns). Written by hand; this check keeps the two
// equal until the plug-in generates this extension.
val packageJson = layout.projectDirectory.file("package.json")
packs.forEach { evaluationDependsOn(it) }
// Each language's id and file patterns, read through Gradle's own types, not the plug-in's.
val packLanguages: Map<String, List<String>> = packs.flatMap { path ->
    val languages = project(path).extensions.getByName("antlr4ide")
        .withGroovyBuilder { getProperty("languages") } as NamedDomainObjectContainer<*>
    languages.map { language ->
        @Suppress("UNCHECKED_CAST")
        val patterns = language.withGroovyBuilder { getProperty("filePatterns") } as Provider<List<String>>
        (language as Named).name to patterns.get()
    }
}.toMap()

val checkLanguages = tasks.register("checkLanguages") {
    description = "Checks that package.json contributes one language per pack, with the pack's file patterns."
    group = "verification"
    val manifest = packageJson.asFile
    inputs.file(manifest)
    inputs.property("languages", packLanguages)
    doLast {
        @Suppress("UNCHECKED_CAST")
        fun json(file: File) = groovy.json.JsonSlurper().parse(file) as Map<String, Any?>

        @Suppress("UNCHECKED_CAST")
        val languages = ((json(manifest)["contributes"] as Map<String, Any?>)["languages"] as List<Map<String, Any?>>)
            .associateBy { it["id"] as String }
        fun strings(value: Any?): Set<String> = (value as List<*>? ?: emptyList<Any>()).map { it as String }.toSet()
        val extension = Regex("""\*(\.[^*?\[\]{}/]+)""")
        val glob = Regex("""[*?\[\]{}]""")
        val problems = mutableListOf<String>()
        val ids = mutableSetOf<String>()
        for ((id, filePatterns) in packLanguages.toSortedMap()) {
            ids += id
            val language = languages[id]
            if (language == null) {
                problems += "package.json has no language $id"
                continue
            }
            // The generator's rule: *.ext is an extension, a plain name a file name, the rest a pattern.
            val patterns = filePatterns.toSet()
            val expected = mapOf(
                "extensions" to patterns.mapNotNull { extension.matchEntire(it)?.groupValues?.get(1) }.toSet(),
                "filenames" to patterns.filter { !glob.containsMatchIn(it) }.toSet(),
                "filenamePatterns" to patterns.filter { glob.containsMatchIn(it) && extension.matchEntire(it) == null }.toSet(),
            )
            for ((key, values) in expected) {
                val actual = strings(language[key])
                if (actual != values) {
                    problems += "language $id: $key is ${actual.sorted()}, but its entry gives ${values.sorted()}"
                }
            }
        }
        (languages.keys - ids).forEach { problems += "package.json has a language $it that no pack serves" }
        if (problems.isNotEmpty()) {
            throw GradleException(problems.joinToString("\n", "package.json and the packs disagree:\n"))
        }
    }
}

tasks.check {
    dependsOn(checkLanguages)
}
