# The generator's command line

`antlr4ide-lsp-generator` writes a language pack from ANTLR 4 grammars and their config file. The Gradle plug-in
`io.github.antlr4ide.lsp` runs it on every build, in a separate process, through its entry point
`io.github.antlr4ide.lsp.generator.Main`. That is the only supported way to use it (decision 15): the command line
below is internal to the plug-in, and its commands and options may change in any version without notice.

## generate

```sh
generate --out <dir> [--package <name>] [--examples <dir>] [--own-sources <dir>]... <grammar.g4>...
```

Writes one pack from its grammars. The config file is `<Name>.antlr4ide.json` next to the parser grammar, where
`<Name>` is the grammar's name without `Parser`. A missing config file is written first, with the guessed id, file
patterns and start rule, and `"definitions": null` and `"references": null`. An existing one is never changed.

Everything else goes into the `--out` folder, which the plug-in sets to `build/antlr4ide/<pack>/`:

| File | Contents |
| --- | --- |
| `main/java/<package>/<Id>PackBase.java` | The pack's values from the config file and the grammar |
| `main/java/<package>/<Id>Pack.java` | An empty class extending the base class |
| `main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack` | The pack class's name |
| `test/java/<package>/<Id>PackTest.java` | A test class that runs the examples with the testkit |
| `<Name>.antlr4ide.resolved.json` | The config with every guess filled in |
| `<id>.guesses.json` | The guessed definitions and references, in the config file's format |

| Option | Meaning |
| --- | --- |
| `--out <dir>` | The folder to write to. Required. |
| `--package <name>` | The Java package. Without it, the package in the grammar's `@header`; a run with neither fails, and one with both fails if they differ. |
| `--examples <dir>` | The pack's folder of test examples, which the test class names. A missing folder is written with an empty `valid/`; warnings say what looks wrong in it. Without the option the test class uses the testkit's default, `src/test/antlr4ide/<id>`, and nothing is checked. |
| `--own-sources <dir>` | A source folder whose `<Id>Pack.java` or `<Id>PackTest.java`, in the pack's package, replaces the generated one. May be repeated. |

The run prints one `wrote` line per file, `warning:` lines for problems that do not stop it, and `note:` lines for
guesses that a confirmed list in the config file leaves out. Problems in the grammars or the config file are printed as
`error:` lines and end the run with status 1; a wrong command line ends it with status 2.

## client

```sh
client vscode --dir <dir> [--name <name>] [--prefix <word>] <config.antlr4ide.json>...
```

Writes a VS Code extension project for one or more packs, given by their config files; the grammars lie next to each.
A file that exists is kept, so that edits are never lost: to have one written again, delete it. `--name` is the
extension's name (default: `<first id>-vscode`) and `--prefix` the prefix of its commands and settings, such as
`<prefix>.java.home` (default: the first pack's id). Phase 5e of the plan replaces this command with a client that the
plug-in builds.
