package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The parsed command line: a command, options and files.
 *
 * @param command "generate", "scaffold" or "client"
 * @param editor for the "client" command, the editor, such as "vscode"; otherwise {@code null}
 * @param files the {@code .g4} files, or for the "client" command the packs' config files
 * @param config {@code --config}, or {@code null}
 * @param packageName {@code --package}, or {@code null}
 * @param out {@code --out}, or {@code null}
 * @param guessesDir {@code --guesses-dir}, or {@code null}
 * @param dir {@code --dir}, or {@code null}
 * @param libs every {@code --lib}
 * @param clients every {@code --client}
 * @param name {@code --name}, or {@code null}
 * @param prefix {@code --prefix}, or {@code null}
 * @param flags {@code --force}, {@code --bundle}, {@code --explain}, {@code --write-config} and
 *     {@code --no-build-file} as given
 */
record CommandLine(
    String command,
    String editor,
    List<Path> files,
    Path config,
    String packageName,
    Path out,
    Path guessesDir,
    Path dir,
    List<Path> libs,
    List<String> clients,
    String name,
    String prefix,
    Set<String> flags) {

  static final String USAGE =
      """
      Usage: antlr4ide-lsp-generator generate|scaffold [options] <grammar.g4>...
             antlr4ide-lsp-generator client vscode [options] <config.antlr4ide.json>...

      Commands:
        generate   Write <Name>PackBase.java from the grammars and the config file. Runs on
                   every build.
        scaffold   Write a new pack project: the config file, the pack class, the build file and
                   a test class. Files that exist are skipped. Prints the guessed definitions.
        client     Write an editor client project for one or more packs, given by their config
                   files; the grammars lie next to each. Files that exist are skipped.

      Options:
        --config <file>   The config file (default: <Name>.antlr4ide.json next to the parser
                          grammar).
        --package <name>  The Java package (default: the one in the grammar's @header).
        --out <dir>       generate: the source folder to write to (required).
        --explain         generate: also print the resolved config, guesses included, and
                          the guessed definitions and references.
        --guesses-dir <dir>  generate: the folder for <id>.guesses.json, the guessed
                          definitions and references (default: --out).
        --write-config    generate: write the config file first if it is missing, with
                          the guesses and "definitions": null, "references": null.
        --dir <dir>       scaffold, client: the project folder (default: the current folder).
        --lib <file>      scaffold: an extra Java file the grammar needs, such as
                          LexerAdaptor.java. May be repeated.
        --bundle          scaffold: the build file also builds a runnable server jar.
        --no-build-file   scaffold: write no build.gradle.kts, as when the Gradle plug-in
                          antlr4ideScaffold runs it.
        --client vscode   scaffold: also write a VS Code client in the folder vscode/.
        --name <name>     client: the extension's name (default: <first id>-vscode).
        --prefix <word>   client: the prefix of its commands and settings, such as
                          <prefix>.java.home (default: the first pack's id).
        --force           scaffold, client: overwrite files that exist.
      """;

  private static final Set<String> FLAGS =
      Set.of("--force", "--bundle", "--explain", "--write-config", "--no-build-file");
  private static final Set<String> COMMANDS = Set.of("generate", "scaffold", "client");

  boolean has(String flag) {
    return flags.contains(flag);
  }

  /**
   * Parses the arguments, command first.
   *
   * @throws IllegalArgumentException with a message for the user if the arguments are wrong
   */
  static CommandLine parse(String[] args) {
    if (args.length == 0) {
      throw new IllegalArgumentException("no command given");
    }
    String command = args[0];
    if (!COMMANDS.contains(command)) {
      throw new IllegalArgumentException("unknown command " + command);
    }
    var parser = new Parser(args, command.equals("client") ? 2 : 1);
    String editor = null;
    if (command.equals("client")) {
      if (args.length < 2 || args[1].startsWith("-")) {
        throw new IllegalArgumentException("client needs an editor, such as: client vscode");
      }
      editor = args[1];
    }
    CommandLine line = parser.parse(command, editor);
    line.check();
    return line;
  }

  private void check() {
    if (files.isEmpty()) {
      throw new IllegalArgumentException(
          command.equals("client") ? "no config files given" : "no grammar files given");
    }
    if (command.equals("generate") && out == null) {
      throw new IllegalArgumentException("generate needs --out");
    }
    only("generate", out != null, "--out");
    only("generate", has("--explain"), "--explain");
    only("generate", guessesDir != null, "--guesses-dir");
    only("generate", has("--write-config"), "--write-config");
    only("scaffold", has("--bundle"), "--bundle");
    only("scaffold", has("--no-build-file"), "--no-build-file");
    only("scaffold", !libs.isEmpty(), "--lib");
    only("scaffold", !clients.isEmpty(), "--client");
    only("client", name != null, "--name");
    only("client", prefix != null, "--prefix");
    if (command.equals("generate") && (dir != null || has("--force"))) {
      throw new IllegalArgumentException("--dir and --force do not apply to generate");
    }
    if (command.equals("client") && (config != null || packageName != null)) {
      throw new IllegalArgumentException("--config and --package do not apply to client");
    }
  }

  private void only(String allowed, boolean given, String option) {
    if (given && !command.equals(allowed)) {
      throw new IllegalArgumentException(option + " only applies to " + allowed);
    }
  }

  /** Walks the arguments after the command. */
  private static final class Parser {
    private final String[] args;
    private int next;
    private final List<Path> files = new ArrayList<>();
    private final List<Path> libs = new ArrayList<>();
    private final List<String> clients = new ArrayList<>();
    private final Set<String> flags = new HashSet<>();
    private Path config;
    private String packageName;
    private Path out;
    private Path guessesDir;
    private Path dir;
    private String name;
    private String prefix;

    Parser(String[] args, int first) {
      this.args = args;
      this.next = first;
    }

    CommandLine parse(String command, String editor) {
      while (next < args.length) {
        String arg = args[next++];
        switch (arg) {
          case "--config" -> config = Path.of(value(arg));
          case "--package" -> packageName = value(arg);
          case "--out" -> out = Path.of(value(arg));
          case "--guesses-dir" -> guessesDir = Path.of(value(arg));
          case "--dir" -> dir = Path.of(value(arg));
          case "--lib" -> libs.add(Path.of(value(arg)));
          case "--client" -> clients.add(value(arg));
          case "--name" -> name = value(arg);
          case "--prefix" -> prefix = value(arg);
          default -> other(arg);
        }
      }
      return new CommandLine(
          command,
          editor,
          files,
          config,
          packageName,
          out,
          guessesDir,
          dir,
          libs,
          List.copyOf(clients),
          name,
          prefix,
          Set.copyOf(flags));
    }

    private void other(String arg) {
      if (FLAGS.contains(arg)) {
        flags.add(arg);
      } else if (arg.startsWith("-")) {
        throw new IllegalArgumentException("unknown option " + arg);
      } else {
        files.add(Path.of(arg));
      }
    }

    private String value(String option) {
      if (next >= args.length) {
        throw new IllegalArgumentException(option + " needs a value");
      }
      return args[next++];
    }
  }
}
