package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The parsed command line: a command, options and grammar files.
 *
 * @param command {@code generate} or {@code scaffold}
 * @param grammars the {@code .g4} files
 * @param config {@code --config}, or {@code null}
 * @param packageName {@code --package}, or {@code null}
 * @param out {@code --out}, or {@code null}
 * @param dir {@code --dir}, or {@code null}
 * @param libs every {@code --lib}
 * @param flags {@code --force}, {@code --bundle} and {@code --explain} as given
 */
record CommandLine(
    String command,
    List<Path> grammars,
    Path config,
    String packageName,
    Path out,
    Path dir,
    List<Path> libs,
    Set<String> flags) {

  static final String USAGE =
      """
      Usage: antlr4ide-lsp-generator <command> [options] <grammar.g4>...

      Commands:
        generate   Write <Name>PackBase.java from the grammars and the config file. Runs on
                   every build.
        scaffold   Write a new pack project: the config file, the pack class, the build file and
                   a test class. Files that exist are skipped. Prints suggested definitions.

      Options:
        --config <file>   The config file (default: <Name>.antlr4ide.json next to the parser
                          grammar).
        --package <name>  The Java package (default: the one in the grammar's @header).
        --out <dir>       generate: the source folder to write to (required).
        --explain         generate: also print the resolved config, guesses included, and
                          suggested definitions and references.
        --dir <dir>       scaffold: the pack's project folder (default: the current folder).
        --lib <file>      scaffold: an extra Java file the grammar needs, such as
                          LexerAdaptor.java. May be repeated.
        --bundle          scaffold: add a task that builds a runnable server jar.
        --force           scaffold: overwrite files that exist.
      """;

  private static final Set<String> FLAGS = Set.of("--force", "--bundle", "--explain");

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
    if (!command.equals("generate") && !command.equals("scaffold")) {
      throw new IllegalArgumentException("unknown command " + command);
    }
    var parser = new Parser(args);
    CommandLine line = parser.parse(command);
    line.check();
    return line;
  }

  private void check() {
    if (grammars.isEmpty()) {
      throw new IllegalArgumentException("no grammar files given");
    }
    boolean generate = command.equals("generate");
    if (generate && out == null) {
      throw new IllegalArgumentException("generate needs --out");
    }
    for (String flag : generate ? Set.of("--force", "--bundle") : Set.of("--explain")) {
      if (has(flag)) {
        throw new IllegalArgumentException(flag + " does not apply to " + command);
      }
    }
    if (generate && (dir != null || !libs.isEmpty())) {
      throw new IllegalArgumentException("--dir and --lib only apply to scaffold");
    }
    if (!generate && out != null) {
      throw new IllegalArgumentException("--out only applies to generate");
    }
  }

  /** Walks the arguments after the command. */
  private static final class Parser {
    private final String[] args;
    private int next = 1;
    private final List<Path> grammars = new ArrayList<>();
    private final List<Path> libs = new ArrayList<>();
    private final Set<String> flags = new java.util.HashSet<>();
    private Path config;
    private String packageName;
    private Path out;
    private Path dir;

    Parser(String[] args) {
      this.args = args;
    }

    CommandLine parse(String command) {
      while (next < args.length) {
        String arg = args[next++];
        switch (arg) {
          case "--config" -> config = Path.of(value(arg));
          case "--package" -> packageName = value(arg);
          case "--out" -> out = Path.of(value(arg));
          case "--dir" -> dir = Path.of(value(arg));
          case "--lib" -> libs.add(Path.of(value(arg)));
          default -> other(arg);
        }
      }
      return new CommandLine(
          command, grammars, config, packageName, out, dir, libs, Set.copyOf(flags));
    }

    private void other(String arg) {
      if (FLAGS.contains(arg)) {
        flags.add(arg);
      } else if (arg.startsWith("-")) {
        throw new IllegalArgumentException("unknown option " + arg);
      } else {
        grammars.add(Path.of(arg));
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
