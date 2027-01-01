package io.github.antlr4ide.lsp.generator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The parsed command line: a command, options and languages. It is internal to the Gradle plug-in,
 * which runs it on every build; its options may change between versions (decision 15).
 *
 * @param command "generate" or "client"
 * @param editor for the "client" command, the editor, such as "vscode"; otherwise {@code null}
 * @param languages the languages, one for "generate", each with its grammars
 * @param packageName {@code --package}, or {@code null}
 * @param out {@code --out}, or {@code null}
 * @param examples {@code --examples}, or {@code null}
 * @param ownSources every {@code --own-sources}
 * @param settings {@code --settings}, or {@code null}
 * @param vscode {@code --vscode}
 * @param name {@code --name}, or {@code null}
 * @param version {@code --version}, or {@code null}
 * @param publisher {@code --publisher}, or {@code null}
 * @param displayName {@code --display-name}, or {@code null}
 * @param icon {@code --icon}, or {@code null}
 */
record CommandLine(
    String command,
    String editor,
    List<Language> languages,
    String packageName,
    Path out,
    Path examples,
    List<Path> ownSources,
    Path settings,
    boolean vscode,
    String name,
    String version,
    String publisher,
    String displayName,
    Path icon) {

  static final String USAGE =
      """
      Usage: antlr4ide-lsp-generator generate [options] <language>
             antlr4ide-lsp-generator client vscode [options] <language>...

      The Gradle plug-in io.github.antlr4ide.lsp runs this on every build, with the languages
      of its build file. The options are internal to it and may change between versions.

      Commands:
        generate   Write one language's pack.
        client     Write an editor client's files for one or more languages.

      A language is its entry in the build file:
        --language <id> [--file-pattern <pattern>]... [--start-rule <rule>]
            [--open-completion-after <character>]... <grammar.g4>...
        The grammars are the parser or combined grammar and its lexer grammar.

      Options:
        --out <dir>          the folder to write to (required). generate: main/java,
                             main/resources, test/java, and the guessed highlighting.json
                             and navigation.json.
                             client: package.json, language-configuration/ and the icon.
        --package <name>     generate: the Java package (default: the one in the grammar's
                             @header).
        --examples <dir>     generate: the pack's folder of test examples, which the test
                             class names.
        --own-sources <dir>  generate: a source folder whose <Name>Pack.java or
                             <Name>PackTest.java replaces the generated one. May be repeated.
        --settings <dir>     the folder whose <id>/highlighting.json, <id>/navigation.json
                             and <id>/vscode/language-configuration.json replace the
                             guesses.
        --vscode             generate: write the guessed vscode/language-configuration.json
                             too.
        --name <name>        client: the extension's name, also the prefix of its commands
                             and settings (required).
        --version <version>  client: the extension's version (required).
        --publisher <name>   client: the extension's publisher (default: a placeholder, with
                             a warning).
        --display-name <n>   client: the extension's display name (default: its name).
        --icon <file>        client: the extension's icon.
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
    if (languages.isEmpty()) {
      throw new IllegalArgumentException("no --language given");
    }
    if (command.equals("generate") && languages.size() > 1) {
      throw new IllegalArgumentException("generate takes one --language");
    }
    for (Language language : languages) {
      if (language.grammars().isEmpty()) {
        throw new IllegalArgumentException(
            "--language " + language.id() + ": no grammar files given");
      }
    }
    if (out == null) {
      throw new IllegalArgumentException(command + " needs --out");
    }
    if (command.equals("client")) {
      required(name != null, "--name");
      required(version != null, "--version");
    }
    only("generate", packageName != null, "--package");
    only("generate", examples != null, "--examples");
    only("generate", !ownSources.isEmpty(), "--own-sources");
    only("generate", vscode, "--vscode");
    only("client", name != null, "--name");
    only("client", version != null, "--version");
    only("client", publisher != null, "--publisher");
    only("client", displayName != null, "--display-name");
    only("client", icon != null, "--icon");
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
    private final List<Language> languages = new ArrayList<>();
    private final List<Path> ownSources = new ArrayList<>();
    private LanguageArgs language;
    private String packageName;
    private Path out;
    private Path examples;
    private Path settings;
    private boolean vscode;
    private String name;
    private String version;
    private String publisher;
    private String displayName;
    private Path icon;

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
          case "--vscode" -> vscode = true;
          case "--name" -> name = value(arg);
          case "--version" -> version = value(arg);
          case "--publisher" -> publisher = value(arg);
          case "--display-name" -> displayName = value(arg);
          case "--icon" -> icon = Path.of(value(arg));
          case "--language" -> {
            endLanguage();
            language = new LanguageArgs(value(arg));
          }
          case "--file-pattern" -> current(arg).filePatterns.add(value(arg));
          case "--start-rule" -> current(arg).startRule = value(arg);
          case "--open-completion-after" -> current(arg).openCompletionAfter.add(value(arg));
          default -> file(arg);
        }
      }
      endLanguage();
      return new CommandLine(
          command,
          editor,
          List.copyOf(languages),
          packageName,
          out,
          examples,
          List.copyOf(ownSources),
          settings,
          vscode,
          name,
          version,
          publisher,
          displayName,
          icon);
    }

    private void endLanguage() {
      if (language != null) {
        languages.add(language.toLanguage());
      }
    }

    private LanguageArgs current(String arg) {
      if (language == null) {
        throw new IllegalArgumentException(arg + " needs a --language before it");
      }
      return language;
    }

    private void file(String arg) {
      if (arg.startsWith("-")) {
        throw new IllegalArgumentException("unknown option " + arg);
      }
      current(arg).grammars.add(Path.of(arg));
    }

    private String value(String option) {
      if (next >= args.length) {
        throw new IllegalArgumentException(option + " needs a value");
      }
      return args[next++];
    }
  }

  /** The arguments of one {@code --language}, as they come. */
  private static final class LanguageArgs {
    private final String id;
    private final List<Path> grammars = new ArrayList<>();
    private final List<String> filePatterns = new ArrayList<>();
    private final List<String> openCompletionAfter = new ArrayList<>();
    private String startRule;

    LanguageArgs(String id) {
      this.id = id;
    }

    Language toLanguage() {
      return new Language(id, grammars, filePatterns, startRule, openCompletionAfter);
    }
  }
}
