package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The parsed command line: a command, options and files. It is internal to the Gradle plug-in,
 * which runs it on every build; its options may change between versions (decision 15).
 *
 * @param command "generate" or "client"
 * @param editor for the "client" command, the editor, such as "vscode"; otherwise {@code null}
 * @param files the {@code .g4} files, or for the "client" command the packs' config files
 * @param packageName {@code --package}, or {@code null}
 * @param out {@code --out}, or {@code null}
 * @param examples {@code --examples}, or {@code null}
 * @param ownSources every {@code --own-sources}
 * @param settings {@code --settings}, or {@code null}
 * @param overrides {@code --overrides}, or {@code null}
 * @param name {@code --name}, or {@code null}
 * @param version {@code --version}, or {@code null}
 */
record CommandLine(
    String command,
    String editor,
    List<Path> files,
    String packageName,
    Path out,
    Path examples,
    List<Path> ownSources,
    Path settings,
    Path overrides,
    String name,
    String version) {

  static final String USAGE =
      """
      Usage: antlr4ide-lsp-generator generate [options] <grammar.g4>...
             antlr4ide-lsp-generator client vscode [options] <config.antlr4ide.json>...

      The Gradle plug-in io.github.antlr4ide.lsp runs this on every build. The options are
      internal to it and may change between versions.

      Commands:
        generate   Write the pack from the grammars and their config file,
                   <Name>.antlr4ide.json next to the parser grammar, which is written first
                   if it is missing.
        client     Write an editor client's files for one or more packs, given by their
                   config files; the grammars lie next to each. The project's override files
                   are merged in; a missing package.override.json is written first.

      Options:
        --out <dir>          the folder to write to (required). generate: main/java,
                             main/resources, test/java, and the guessed highlighting.json
                             and navigation.json.
                             client: package.json and language-configuration/.
        --package <name>     generate: the Java package (default: the one in the grammar's
                             @header).
        --examples <dir>     generate: the pack's folder of test examples, which the test
                             class names.
        --own-sources <dir>  generate: a source folder whose <Name>Pack.java or
                             <Name>PackTest.java replaces the generated one. May be repeated.
        --settings <dir>     generate: the folder whose <id>/highlighting.json and
                             <id>/navigation.json replace the guesses.
        --overrides <dir>    client: the folder of the override files (required).
        --name <name>        client: the extension's name, also the prefix of its commands
                             and settings unless the override file sets one (required).
        --version <version>  client: the extension's version (required).
      """;

  private static final Set<String> COMMANDS = Set.of("generate", "client");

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
    if (out == null) {
      throw new IllegalArgumentException(command + " needs --out");
    }
    if (command.equals("client")) {
      required(overrides != null, "--overrides");
      required(name != null, "--name");
      required(version != null, "--version");
    }
    only("generate", packageName != null, "--package");
    only("generate", examples != null, "--examples");
    only("generate", !ownSources.isEmpty(), "--own-sources");
    only("generate", settings != null, "--settings");
    only("client", overrides != null, "--overrides");
    only("client", name != null, "--name");
    only("client", version != null, "--version");
  }

  private void required(boolean given, String option) {
    if (!given) {
      throw new IllegalArgumentException(command + " needs " + option);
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
    private final List<Path> ownSources = new ArrayList<>();
    private String packageName;
    private Path out;
    private Path examples;
    private Path settings;
    private Path overrides;
    private String name;
    private String version;

    Parser(String[] args, int first) {
      this.args = args;
      this.next = first;
    }

    CommandLine parse(String command, String editor) {
      while (next < args.length) {
        String arg = args[next++];
        switch (arg) {
          case "--package" -> packageName = value(arg);
          case "--out" -> out = Path.of(value(arg));
          case "--examples" -> examples = Path.of(value(arg));
          case "--own-sources" -> ownSources.add(Path.of(value(arg)));
          case "--settings" -> settings = Path.of(value(arg));
          case "--overrides" -> overrides = Path.of(value(arg));
          case "--name" -> name = value(arg);
          case "--version" -> version = value(arg);
          default -> file(arg);
        }
      }
      return new CommandLine(
          command,
          editor,
          List.copyOf(files),
          packageName,
          out,
          examples,
          List.copyOf(ownSources),
          settings,
          overrides,
          name,
          version);
    }

    private void file(String arg) {
      if (arg.startsWith("-")) {
        throw new IllegalArgumentException("unknown option " + arg);
      }
      files.add(Path.of(arg));
    }

    private String value(String option) {
      if (next >= args.length) {
        throw new IllegalArgumentException(option + " needs a value");
      }
      return args[next++];
    }
  }
}
