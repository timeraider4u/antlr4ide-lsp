// One coverage report for all Java modules: ./gradlew testCodeCoverageReport
// Unlike the per-module reports, it counts code run by another module's tests (the packs' tests go
// through testkit and core) and it includes modules without tests of their own (pack-api).
plugins {
    base
    id("jacoco-report-aggregation")
    // Loaded here once, so that every project shares their classes (Spotless's build service needs
    // that) whether it applies them through a convention or next to the pack plug-in.
    id("antlr4ide.java-module") apply false
    id("io.github.antlr4ide.pack") apply false
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

dependencies {
    jacocoAggregation(project(":pack-api"))
    jacocoAggregation(project(":core"))
    jacocoAggregation(project(":testkit"))
    jacocoAggregation(project(":generator"))
    jacocoAggregation(project(":pack-antlr4"))
    jacocoAggregation(project(":kefax-pack-dotconfig"))
    jacocoAggregation(project(":kefax-pack-kbuild"))
    jacocoAggregation(project(":kefax-pack-cmdargs"))
}

reporting {
    reports {
        register<JacocoCoverageReport>("testCodeCoverageReport") {
            testSuiteName = "test"
        }
    }
}

// As in the per-module reports: leave out the parsers generated from .g4 files. ANTLR writes them
// flat, without package folders, so they are matched by class name.
val generatedParsers =
    files(subprojects.map { it.layout.buildDirectory.dir("generated-src/antlr/main") })
        .asFileTree
        .matching { include("**/*.java") }

tasks.named<JacocoReport>("testCodeCoverageReport") {
    reports {
        xml.required = true
        html.required = true
    }
    val generatedNames = provider { generatedParsers.files.map { it.nameWithoutExtension }.toSet() }
    val allClasses = files(classDirectories.from.toList())
    classDirectories.setFrom(
        allClasses.asFileTree.matching {
            exclude { !it.isDirectory && it.name.removeSuffix(".class").substringBefore('$') in generatedNames.get() }
        }
    )
}

// The 400-line convention for every code file. Checkstyle (Java) and oxlint (TypeScript) check it
// too, with their own counting; this task covers the rest (Gradle scripts, grammars, templates)
// and lists every file over the limit in one run. Exceptions: config/file-length-exceptions.txt.
val maxFileLines = 400
val exceptionsFile = layout.projectDirectory.file("config/file-length-exceptions.txt")
val codeFiles = fileTree(layout.projectDirectory) {
    include("**/*.java", "**/*.kt", "**/*.kts", "**/*.ts", "**/*.g4", "**/*.stg")
    // Build output, installed packages, and test data that is not code of this project.
    exclude("**/build/**", "**/.gradle/**", "**/node_modules/**", "**/dist/**", "**/.vscode-test/**")
    exclude("**/src/test/suites/**", "**/test/e2e/workspace/**")
}

val checkFileLength = tasks.register("checkFileLength") {
    description = "Checks that every code file has at most $maxFileLines lines, apart from the listed exceptions."
    group = "verification"
    val root = layout.projectDirectory.asFile
    val files = codeFiles
    val exceptions = exceptionsFile.asFile
    inputs.files(files)
    inputs.file(exceptions)
    doLast {
        val allowed = exceptions.readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toSet()
        val lengths = files.files.associate { it.relativeTo(root).invariantSeparatorsPath to it.readLines().size }
        val tooLong = lengths.filter { (path, lines) -> lines > maxFileLines && path !in allowed }
        val stale = allowed.filter { (lengths[it] ?: 0) <= maxFileLines }
        val problems = tooLong.toSortedMap().map { (path, lines) -> "$path has $lines lines" } +
            stale.sorted().map { "$it is listed in ${exceptions.name} but is not over the limit (or is gone)" }
        if (problems.isNotEmpty()) {
            throw GradleException(
                problems.joinToString("\n", "Files over $maxFileLines lines (split them, or list a reason in ${exceptions.name}):\n")
            )
        }
    }
}

tasks.check {
    dependsOn(checkFileLength)
}

// The plug-in is a build of its own (gradle-plugin/): its tests and checks run with this one.
tasks.check {
    dependsOn(gradle.includedBuild("gradle-plugin").task(":check"))
}
