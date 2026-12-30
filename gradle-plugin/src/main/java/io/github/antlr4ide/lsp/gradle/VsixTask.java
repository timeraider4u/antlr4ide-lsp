package io.github.antlr4ide.lsp.gradle;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ArchiveOperations;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.FileTree;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputDirectory;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.process.ExecOperations;

/**
 * Packages an unpacked VS Code extension as a .vsix with vsce, on a Node that the task downloads
 * (see {@link NodeDistribution}). vsce comes from the package.json and lock file in the plug-in
 * jar, installed once with {@code npm ci}. Node and vsce are kept in the tools folder, which all
 * builds of a machine share.
 */
public abstract class VsixTask extends DefaultTask {

  /** The vsce project in the plug-in jar: its package.json and lock file. */
  static final String VSCE = "vsce/";

  /** The unpacked extension. */
  @InputDirectory
  @PathSensitive(PathSensitivity.RELATIVE)
  public abstract DirectoryProperty getExtensionDirectory();

  /** The .vsix to write. */
  @OutputFile
  public abstract RegularFileProperty getVsixFile();

  /** The Node version that runs vsce. */
  @Input
  public abstract Property<String> getNodeVersion();

  /** The vsce lock file's SHA-256: a new vsce may package differently. */
  @Input
  public abstract Property<String> getVsceLock();

  /** Where Node is downloaded from; {@link NodeDistribution#DIST_URL} by default. */
  @Internal
  public abstract Property<String> getNodeDistributionUrl();

  /** The folder that holds Node and vsce, shared by every build. */
  @Internal
  public abstract DirectoryProperty getToolsDirectory();

  /** Whether Gradle runs with {@code --offline}. */
  @Internal
  public abstract Property<Boolean> getOffline();

  // Gradle's services, injected into the subclass that Gradle generates for the task. Error Prone's
  // check is for Guice and Dagger, which do not inject abstract methods.
  @Inject
  @SuppressWarnings("JavaxInjectOnAbstractMethod")
  protected abstract ExecOperations getExec();

  @Inject
  @SuppressWarnings("JavaxInjectOnAbstractMethod")
  protected abstract ArchiveOperations getArchives();

  @Inject
  @SuppressWarnings("JavaxInjectOnAbstractMethod")
  protected abstract FileSystemOperations getFiles();

  @TaskAction
  void packageVsix() throws IOException {
    Path tools = getToolsDirectory().get().getAsFile().toPath();
    var node =
        new NodeDistribution(
            URI.create(getNodeDistributionUrl().get()),
            getNodeVersion().get(),
            NodeDistribution.Platform.current(),
            tools.resolve("nodejs"));
    Path home = node.install(this::unpack, getOffline().get());
    Path nodeExe = node.platform().node(home);
    Path vsce = installVsce(nodeExe, node.platform().npm(home), tools);
    Path vsix = getVsixFile().get().getAsFile().toPath();
    Files.createDirectories(vsix.getParent());
    Files.deleteIfExists(vsix);
    // Every file of the extension folder belongs in the .vsix; the file only stops vsce's warning.
    Path ignore = getTemporaryDir().toPath().resolve(".vscodeignore");
    Files.writeString(ignore, "# Nothing is left out.\n");
    run(
        nodeExe,
        getExtensionDirectory().get().getAsFile().toPath(),
        vsceArguments(vsce, ignore, vsix));
  }

  /** vsce's command line: the extension has no node_modules, as extension.js is bundled. */
  static List<String> vsceArguments(Path vsce, Path ignoreFile, Path vsix) {
    return List.of(
        vsce.toString(),
        "package",
        "--no-dependencies",
        "--ignoreFile",
        ignoreFile.toString(),
        "--out",
        vsix.toString());
  }

  /** npm's command line to install vsce: no install scripts run in the build. */
  static List<String> npmArguments(Path npm) {
    return List.of(npm.toString(), "ci", "--ignore-scripts", "--no-audit", "--no-fund");
  }

  private Path installVsce(Path nodeExe, Path npm, Path tools) {
    Path target = tools.resolve("vsce").resolve(getVsceLock().get().substring(0, 16));
    if (!Files.isDirectory(target) && getOffline().get()) {
      throw new GradleException(
          "vsce is needed to package the .vsix, but Gradle is offline. Build once online, and it"
              + " stays in "
              + target);
    }
    Path home =
        CachedInstall.once(
            target,
            tmp -> {
              Path project = tmp.resolve("vsce");
              VscodeTasks.copyResource(VSCE + "package.json", project.resolve("package.json"));
              VscodeTasks.copyResource(
                  VSCE + "package-lock.json", project.resolve("package-lock.json"));
              run(nodeExe, project, npmArguments(npm));
              return project;
            });
    return home.resolve("node_modules/@vscode/vsce/vsce");
  }

  private void run(Path nodeExe, Path workingDir, List<String> arguments) {
    getExec()
        .exec(spec -> {
          spec.setExecutable(nodeExe.toString());
          spec.args(arguments);
          spec.setWorkingDir(workingDir.toFile());
        });
  }

  /** Unpacks only node and npm: the rest of a release, and its symbolic links, are not needed. */
  void unpack(Path archive, NodeDistribution.Platform platform, Path target) {
    FileTree tree =
        platform.windows()
            ? getArchives().zipTree(archive.toFile())
            : getArchives().tarTree(getArchives().gzip(archive.toFile()));
    String folder = archive.getFileName().toString().replaceFirst("\\.(zip|tar\\.gz)$", "");
    String node = platform.windows() ? "node.exe" : "bin/node";
    getFiles()
        .copy(spec -> {
          spec.from(tree);
          spec.include(folder + "/" + node, folder + "/LICENSE");
          spec.include(folder + "/" + platform.npmFolder() + "/**");
          spec.into(target.toFile());
        });
  }

  /** The SHA-256 of the vsce lock file in the plug-in jar. */
  static String vsceLockHash() {
    String name = VSCE + "package-lock.json";
    try (InputStream in = VsixTask.class.getResourceAsStream(name)) {
      if (in == null) {
        throw new IllegalStateException(name + " is missing from the plug-in jar");
      }
      return NodeDistribution.sha256(in);
    } catch (IOException e) {
      throw new GradleException("Cannot read " + name, e);
    }
  }
}
