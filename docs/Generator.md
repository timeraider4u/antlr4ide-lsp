# The generator's command line

`antlr4ide-lsp-generator` writes a language pack from ANTLR 4 grammars and their config file. The Gradle plug-in
`io.github.antlr4ide.lsp` runs it on every build, in a separate process, through its entry point
`io.github.antlr4ide.lsp.generator.Main`. That is the only supported way to use it (decision 15): the command line
below is internal to the plug-in, and its commands and options may change in any version without notice.

## generate

```sh
generate --out <dir> [--package <name>] [--examples <dir>] [--own-sources <dir>]... [--settings <dir>] <grammar.g4>...
```

Writes one pack from its grammars. The config file is `<Name>.antlr4ide.json` next to the parser grammar, where
`<Name>` is the grammar's name without `Parser`. A missing config file is written first, with the guessed id, file
patterns and start rule. An existing one is never changed. The pack's own `highlighting.json` and `navigation.json`,
in the `<id>/` folder of `--settings`, replace the guesses completely where they exist.

Everything else goes into the `--out` folder, which the plug-in sets to `build/antlr4ide/<pack>/`:

| File | Contents |
| --- | --- |
| `main/java/<package>/<Id>PackBase.java` | The pack's values from the config file and the grammar |
| `main/java/<package>/<Id>Pack.java` | An empty class extending the base class |
| `main/resources/META-INF/services/io.github.antlr4ide.lsp.pack.LanguagePack` | The pack class's name |
| `test/java/<package>/<Id>PackTest.java` | A test class that runs the examples with the testkit |
| `highlighting.json` | The guessed highlights, in the format of the pack's own file |
| `navigation.json` | The guessed definitions and references, in the format of the pack's own file |

| Option | Meaning |
| --- | --- |
| `--out <dir>` | The folder to write to. Required. |
| `--package <name>` | The Java package. Without it, the package in the grammar's `@header`; a run with neither fails, and one with both fails if they differ. |
| `--examples <dir>` | The pack's folder of test examples, which the test class names. Without the option the test class uses the testkit's default, `src/test/antlr4ide/<id>`. The generator writes nothing there. |
| `--own-sources <dir>` | A source folder whose `<Id>Pack.java` or `<Id>PackTest.java`, in the pack's package, replaces the generated one. May be repeated. |
| `--settings <dir>` | The folder whose `<id>/highlighting.json` and `<id>/navigation.json` replace the guesses; the plug-in sets it to `src/main/antlr4ide`. Without it, the pack uses the guesses. |

The run prints one `wrote` line per file, `warning:` lines for problems in the grammars that do not stop it, and
`note:` lines for guesses that the pack's own `navigation.json` leaves out. Problems in the grammars, the config file
or the settings files are printed as `error:` lines and end the run with status 1; a wrong command line ends it with
status 2.

## client

```sh
client vscode --out <dir> --overrides <dir> --name <name> --version <version> <config.antlr4ide.json>...
```

Writes the generated files of a VS Code extension for one or more packs, given by their config files; the grammars lie
next to each. Into `--out` go `package.json`, with one language per pack, and `language-configuration/<id>.json` per
pack. `--overrides` is the project's folder of override files: `package.override.json` is merged into `package.json`
and is written first if it is missing, with a publisher and a display name; `language-configuration/<id>.override.json`
is merged into that pack's file if it exists. The override wins; languages are matched by `id` and commands by
`command`, any other list is replaced, `null` removes a key and `$schema` is dropped. `--name` is the extension's name
and the prefix of its commands and settings, such as `<name>.java.home`, unless the override sets `"antlr4ide": {
"prefix": ... }`. `--version` is its version; a `-SNAPSHOT` version loses the suffix, with a note not to publish the
extension. The extension's code is the generic `extension.js` of `antlr4ide-lsp-vscode-client`, which the plug-in adds.
