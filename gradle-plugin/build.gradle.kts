import com.github.gradle.node.npm.task.NpmTask
import java.util.Properties

// The Gradle plug-in io.github.antlr4ide.lsp. It only configures builds: the generator, ANTLR and the
// pack's dependencies are resolved by the build that applies it, at the plug-in's own version.
plugins {
    `java-gradle-plugin`
    id("antlr4ide.code-checks")
    alias(libs.plugins.node.gradle)
}

val repositoryProperties = Properties().apply {
    file("../gradle.properties").reader().use { load(it) }
}

group = "io.github.antlr4ide"
version = repositoryProperties.getProperty("version")
base.archivesName = "antlr4ide-lsp-gradle-plugin"
description = "Builds an antlr4ide-lsp language server, one pack per folder of ANTLR 4 grammars"

gradlePlugin {
    plugins {
        create("lsp") {
            id = "io.github.antlr4ide.lsp"
            implementationClass = "io.github.antlr4ide.lsp.gradle.Antlr4ideLspPlugin"
            displayName = "antlr4ide-lsp language server"
            description = project.description
        }
    }
}

java {
    // Compiled with Java 25 for Error Prone, but for Java 17: the plug-in runs in Gradle's own JVM,
    // and any Java 17 or newer starts a build.
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get())
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 17
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

checkstyle {
    configDirectory = layout.projectDirectory.dir("../config/checkstyle")
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// The versions the plug-in adds to a pack's build: its own, for the antlr4ide-lsp artifacts, ANTLR's,
// and the Node that packages a .vsix.
val versions = mapOf(
    "version" to project.version.toString(),
    "antlrVersion" to libs.versions.antlr.get(),
    "nodejsVersion" to libs.versions.nodejs.get(),
)
tasks.processResources {
    inputs.properties(versions)
    filesMatching("**/plugin.properties") {
        expand(versions)
    }
}

// The generic VS Code extension (decision 24): vscode-client bundled into one extension.js, which
// the plug-in puts into every extension it builds. esbuild runs on a Node that Gradle downloads.
val vscodeClient = layout.projectDirectory.dir("../vscode-client")
node {
    download = true
    version = libs.versions.nodejs.get()
    npmInstallCommand = "ci"
    nodeProjectDir = vscodeClient.asFile
    // The repository is declared in settings.gradle.kts.
    distBaseUrl.set(null as String?)
}

val bundleVscodeExtension = tasks.register<NpmTask>("bundleVscodeExtension") {
    description = "Bundles vscode-client's generic extension into one extension.js."
    group = "build"
    dependsOn(tasks.npmInstall)
    args = listOf("run", "bundle")
    inputs.dir(vscodeClient.dir("src")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(vscodeClient.file("package.json"), vscodeClient.file("package-lock.json"))
    outputs.file(vscodeClient.file("dist/bundle/extension.js"))
}

tasks.processResources {
    from(bundleVscodeExtension) {
        into("io/github/antlr4ide/lsp/gradle/vscode")
    }
}

// vsce, which a pack's build installs from this package.json and lock file to package the .vsix.
tasks.processResources {
    from(layout.projectDirectory.dir("src/main/vsce")) {
        include("package.json", "package-lock.json")
        into("io/github/antlr4ide/lsp/gradle/vsce")
    }
}
