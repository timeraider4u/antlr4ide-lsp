# The generator's command line

`antlr4ide-lsp-generator` writes a language pack from ANTLR 4 grammars and the language's entry in the build file.
The Gradle plug-in `io.github.antlr4ide.lsp` runs it on every build, in a separate process, through its entry point
`io.github.antlr4ide.lsp.generator.Main`. That is the only supported way to use it (decision 15): the command line
below is internal to the plug-in, and its commands and options may change in any version without notice.

Both commands take languages as the build file's entries give them, each starting with `--language`:

```sh
--language <id> [--file-pattern <pattern>]... [--start-rule <rule>] [--open-completion-after <character>]... <grammar.g4>...
```

The grammars are the parser or combined grammar and its lexer grammar, as the plug-in finds it through the
parser's `tokenVocab`. The id must be lower case letters, digits and `-`, starting with a letter. At least one
file pattern is required. Without `--start-rule`, the start rule is the grammar's first parser rule.
`--open-completion-after` is a character after which suggestions open by themselves; it may be repeated.

## generate

```sh
generate --out <dir> [--package <name>] [--examples <dir>] [--own-sources <dir>]... [--settings <dir>] [--vscode] <language>
```

Writes one language's pack. The pack's own `highlighting.json` and `navigation.json`, in the `<id>/` folder of
`--settings`, replace the guesses completely where they exist. Nothing is written next to the grammars.

Everything goes into the `--out` folder, which the plug-in sets to `build/antlr4ide/<pack>/`:

| File | Contents |
| --- | --- |
| `main/java/<package>/<Id>PackBase.java` | The pack's values from the entry, the settings files and the grammar |
| `main/java/<package>/<Id>Pack.java` | An empty class extending the base class |
| `main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack` | The pack class's name |
| `test/java/<package>/<Id>PackTest.java` | A test class that runs the examples with the testkit |
| `highlighting.json` | The guessed highlights, in the format of the pack's own file |
| `navigation.json` | The guessed definitions and references, in the format of the pack's own file |
| `vscode-language-configuration.json` | With `--vscode`: the guessed comment markers, brackets and auto-closing pairs, in VS Code's format |

| Option | Meaning |
| --- | --- |
| `--out <dir>` | The folder to write to. Required. |
| `--package <name>` | The Java package. Without it, the package in the grammar's `@header`; a run with neither fails, and one with both fails if they differ. |
| `--examples <dir>` | The pack's folder of test examples, which the test class names. Without the option the test class uses the testkit's default, `src/test/antlr4ide/<id>`. The generator writes nothing there. |
| `--own-sources <dir>` | A source folder whose `<Id>Pack.java` or `<Id>PackTest.java`, in the pack's package, replaces the generated one. May be repeated. |
| `--settings <dir>` | The folder whose `<id>/highlighting.json` and `<id>/navigation.json` replace the guesses; the plug-in sets it to `src/main/antlr4ide`. Without it, the pack uses the guesses. |
| `--vscode` | Also write the guessed `vscode-language-configuration.json`; the plug-in sets it with a `vscode { }` block. |

The run prints one `wrote` line per file, `warning:` lines for problems in the grammars that do not stop it, and
`note:` lines for guesses that the pack's own `navigation.json` leaves out. Problems in the grammars, the entry or the
settings files are printed as `error:` lines, an entry's as `antlr4ide.languages.<id>: <setting>: ...`, and end the
run with status 1; a wrong command line ends it with status 2.

## client

```sh
client vscode --out <dir> [--settings <dir>] --name <name> --version <version> [--publisher <name>]
    [--display-name <name>] [--icon <file>] <language>...
```

Writes the generated files of a VS Code extension for one or more languages. Into `--out` go `package.json`, with one
language per pack, `language-configuration/<id>.json` per pack and the icon as `icon.<ending>`. A pack's own
`vscode-language-configuration.json`, in the `<id>/` folder of `--settings`, is copied as its language configuration
and replaces the guess completely; nothing is merged, and nothing is written into `--settings`. `--name` is the
extension's name and the prefix of its commands and settings, such as `<name>.java.home`. Without `--publisher`, the
publisher is the placeholder `undefined-publisher` and the run prints a `warning:` line; without `--display-name`, the
display name is the extension's name.
`--version` is its version; a `-SNAPSHOT` version loses the suffix, with a note not to publish the extension. The
extension's code is the generic `extension.js` of `antlr4ide-lsp-vscode-client`, which the plug-in adds.
