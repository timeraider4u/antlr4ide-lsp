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

dependencies {
    // The server and every pack this extension supports, with their runtime dependencies.
    server(project(":core"))
    server(project(":kefax-pack-dotconfig"))
    server(project(":pack-antlr4"))
}

tasks.register<Sync>("copyServer") {
    description = "Copies the server and pack jars into vscode/server, where the extension starts them from."
    group = "build"
    from(serverJars)
    into(layout.projectDirectory.dir("server"))
}
