// Shared setup for every Java module: group, published name, Java 25, JUnit 5.
plugins {
    `java-library`
    id("antlr4ide.code-checks")
}

val libs = the<org.gradle.accessors.dm.LibrariesForLibs>()

group = "io.github.antlr4ide"
version = rootProject.version

// Folders keep short names (core/), published artifacts are antlr4ide-lsp-core.
base.archivesName = "antlr4ide-lsp-${project.name}"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
    withSourcesJar()
}

// Every jar carries the licence; THIRD-PARTY-NOTICES covers the antlr4-c3 port in core.
val licenceFiles = listOf("LICENSE", "THIRD-PARTY-NOTICES").map { rootProject.layout.projectDirectory.file(it) }
tasks.withType<Jar>().configureEach {
    from(licenceFiles) { into("META-INF") }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = libs.versions.java.get().toInt()
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    // Testkit suites are read at run time: changing an example file must rerun the tests.
    inputs.files(fileTree("src/test/suites"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("testSuites")
    // -Dantlr4ide.updateExpected=true writes the testkit's golden files (decision 17).
    val update = providers.systemProperty("antlr4ide.updateExpected")
    if (update.isPresent) {
        systemProperty("antlr4ide.updateExpected", update.get())
        outputs.upToDateWhen { false }
    }
}
