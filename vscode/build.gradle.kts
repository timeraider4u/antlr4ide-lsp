// The VS Code client is an npm project. Gradle only supplies the server jars:
//   ./gradlew :vscode:copyServer   then, in this folder: npm ci && npm run package
plugins {
    base
}

val server = configurations.dependencyScope("server")
val serverJars = configurations.resolvable("serverJars") {
    extendsFrom(server.get())
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named("antlr4ide-server"))
    }
}

dependencies {
    server(project(":core"))
}

tasks.register<Sync>("copyServer") {
    description = "Copies the server jars into vscode/server, where the extension starts them from."
    group = "build"
    from(serverJars)
    into(layout.projectDirectory.dir("server"))
}
