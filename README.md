# antlr4ide-lsp

[![Build](https://github.com/timeraider4u/antlr4ide-lsp/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/timeraider4u/antlr4ide-lsp/actions/workflows/build.yml?query=branch%3Amain)
[![Coverage](https://codecov.io/gh/timeraider4u/antlr4ide-lsp/branch/main/graph/badge.svg)](https://codecov.io/gh/timeraider4u/antlr4ide-lsp)
[![Java code style: google-java-format](https://img.shields.io/badge/java%20code%20style-google--java--format-blue)](https://github.com/google/google-java-format)
[![Java checks: Checkstyle](https://img.shields.io/badge/java%20checks-checkstyle-blue)](https://checkstyle.org)
[![Java checks: Error Prone](https://img.shields.io/badge/java%20checks-error%20prone-blue)](https://errorprone.info)
[![TypeScript linter: oxlint](https://img.shields.io/badge/typescript%20linter-oxlint-blue)](https://oxc.rs/docs/guide/usage/linter)
[![TypeScript code style: Prettier](https://img.shields.io/badge/typescript%20code%20style-prettier-blue)](https://prettier.io)

Turns an ANTLR 4 grammar into editor support for any editor that speaks the Language Server Protocol.

## Modules

| Folder | Artifact | Contents |
| --- | --- | --- |
| `pack-api/` | `antlr4ide-lsp-pack-api` | The interface a language pack implements |
| `core/` | `antlr4ide-lsp-core` | The server: protocol, documents, common features |
| `testkit/` | `antlr4ide-lsp-testkit` | Test suites for packs, one JUnit 5 test per example file |
| `generator/` | `antlr4ide-lsp-generator` | Creates a pack from `.g4` grammars and a language's entry in the build file, and the VS Code client's `package.json` |
| `gradle-plugin/` | `io.github.antlr4ide.lsp` (Gradle plug-in) | Builds a language server from the languages in its build file, with the generator |
| `vscode-client/` | `antlr4ide-lsp-vscode-client` (npm) | Library for VS Code extensions: finds Java, starts the server, adds the commands and settings; bundled into the generic `extension.js` that the plug-in ships |
| `vscode/` | `antlr4ide-lsp-vscode` | VS Code extension for every pack in this repository, on `vscode-client` |
| `antlr4-grammar-lsp/` | `antlr4-grammar-lsp` | The language server for ANTLR 4 grammars (`.g4`), on the grammar from grammars-v4 |
| `kefax-lsp/` | not published | The kefax language server: packs for Linux kernel `.config`, `Kbuild` and `.cmd` files (the saved compiler command lines), in one runnable jar |
| `plugin-test/` | not published | A build test for the plug-in: two small packs, one with its package in the grammar's `@header` and one without |

`antlr4-grammar-lsp` and `kefax-lsp` are built with `io.github.antlr4ide.lsp`. `antlr4-grammar-lsp` has one language,
`antlr4`, in the package `io.github.antlr4ide.antlr4`; `./gradlew :antlr4-grammar-lsp:assemble` builds
`antlr4-grammar-lsp/build/libs/antlr4-grammar-lsp-server.jar`. `kefax-lsp` belongs to
[kefax](https://github.com/timeraider4u/kefax) and moves there later. Its build file has three languages
(`dotconfig`, `kbuild`, `cmdargs`), with their grammars in `src/main/antlr/<id>/` and their test examples in
`src/test/antlr4ide/<id>/`. `./gradlew :kefax-lsp:assemble` builds `kefax-lsp/build/libs/kefax-lsp-server.jar`
(`java -jar` runs it).

The server offers syntax errors, highlighting, outline, completion, go to definition, find references, occurrence highlighting and rename for every pack. Navigation works within one file.

## Build

Any Java 17 or newer starts the build. Gradle downloads Java 25 if it is missing.

```sh
./gradlew build                  # compile and test every Java module
./gradlew :vscode:copyServer     # copy the server jars into vscode/server
cd vscode-client && npm ci && npm test && npm run build && cd ..
cd vscode && npm ci && npm run package
```

The build also checks the code: Error Prone while compiling,
formatting with Spotless and google-java-format (Google style), and size and complexity limits with
Checkstyle. Coverage reports land in `*/build/reports/jacoco/`; `./gradlew testCodeCoverageReport`
writes one report for all modules to `build/reports/jacoco/testCodeCoverageReport/`. In `vscode-client/` and `vscode/`,
`npm run lint` runs oxlint with type-aware rules and `npm run format:check` runs Prettier. `./gradlew build` also
checks that `vscode/package.json` has one language per pack, with the file patterns of the language's entry.

```sh
./gradlew spotlessApply          # format the Java code
cd vscode && npm run format      # format the extension (the same in vscode-client)
```

`npm run test:e2e` starts VS Code with the extension and checks errors, completion and outline in a kernel `.config`, go to definition, references and rename in the C grammar, go to definition in a `Kbuild` file, and the outline of a kernel `.cmd` file. It needs Java 25 in `JAVA_HOME` or on the `PATH`, and `VSCODE_EXECUTABLE` can point at an installed VS Code.

## Conventions

- **At most 400 lines per code file.** It is a target to split files by, not a count to squeeze into: a file that
  grows past it is split along its parts. `./gradlew build` checks it for every code file (Java, Kotlin, Gradle
  scripts, TypeScript, grammars, templates), and Checkstyle and oxlint check it again for Java and TypeScript. The few
  exceptions, such as grammars copied unchanged from elsewhere, are listed with their reason in
  `config/file-length-exceptions.txt`. Every line counts, blank lines and comments too: GitHub folds a long new file
  in a pull request, so it takes a click to review.
- Methods of at most 60 lines and a cyclomatic complexity of at most 15, in Java and TypeScript alike (Checkstyle and
  oxlint); in Java also at most 7 parameters.

## Quick start

A language server for a grammar you have, such as `LuaLexer.g4` and `LuaParser.g4` from
[grammars-v4](https://github.com/antlr/grammars-v4):

1. In a new folder, run `gradle init --type basic --dsl kotlin`, and replace `build.gradle.kts` with the build file
   below. Its entry `lua` names the parser grammar and the file patterns.
2. Put the grammars into `src/main/antlr/lua/`. Java base classes they need go to `src/main/java`, with their
   package line added.
3. Run `./gradlew build`. It builds `build/libs/<project>-server.jar`. Highlighting and go to definition already
   work from the guesses in `build/antlr4ide/lua/highlighting.json` and `navigation.json`; to correct them, copy a
   file to `src/main/antlr4ide/lua/` and edit it there.
4. Add example files anywhere below `src/test/antlr4ide/lua/`. Every build tests them and writes what it found to
   `build/antlr4ide/actual/lua/`; copy the files you want to keep next to the examples.

The plug-in is published with the first release; until then the quick start only works inside
this repository.

## Make a language server

A language server is one project with the Gradle plug-in `io.github.antlr4ide.lsp`. Its whole build file:

```kotlin
plugins {
    id("io.github.antlr4ide.lsp") version "0.1.0"
}

repositories {
    mavenCentral()
}

group = "com.example" // the packs' Java package is the group plus the language id

antlr4ide {
    languages {
        register("lua") { grammar = "lua/LuaParser.g4"; filePatterns = listOf("*.lua") }
    }
}
```

Each entry of `languages` is one pack; its name is the language id, which also names the pack's folders. `grammar`
is the parser or combined grammar, as a path relative to `src/main/antlr`. A separate lexer grammar is the one the
parser's `tokenVocab` option names, such as `LuaLexer.g4`, in the same folder; the build fails if it is missing.
`filePatterns` are the file names or globs of the language. Two settings are optional: `startRule`, the parser rule
that matches a whole file (by default the grammar's first parser rule), and `openCompletionAfter`, the characters
after which suggestions open by themselves, such as `listOf("=")`. A build with no entries builds an empty server;
grammars without an entry are left out.

Every build generates everything into `build/`, the pack's own files into `build/antlr4ide/<id>/`:

- the lexer and parser (`generate<Pack>GrammarSource`), in the grammar's `@header` package, or else in
  `<group>.<id>`;
- `<Id>PackBase` and an empty `<Id>Pack` extending it (`antlr4ideGenerate<Pack>`), and the guesses as
  `highlighting.json` and `navigation.json`;
- the `META-INF/services` entry for every pack;
- a JUnit test class, `<Id>PackTest`, that runs the examples in `src/test/antlr4ide/<id>/`.

Your own `<Id>Pack.java` in `src/main/java`, or `<Id>PackTest.java` in `src/test/java`, in the same package, replaces
the generated one. The build writes nothing into `src/`. `assemble`, and so `build`, also writes
`build/libs/<project>-server.jar`, the core and every pack in one runnable jar. The project's tests find it in the system property `antlr4ide.serverJar`.

How the parts of one pack fit together, from the files you write (left) to the server that uses the pack:

```mermaid
flowchart LR
    grammar["calc/CalcLexer.g4<br/>calc/CalcParser.g4"]
    config["build.gradle.kts<br/>languages: calc<br/>grammar, file patterns"]
    settings["src/main/antlr4ide/calc/<br/>highlighting.json, navigation.json<br/>optional"]
    antlr["ANTLR<br/>generateCalcGrammarSource"]
    generator["generator<br/>antlr4ideGenerateCalc"]
    parser["CalcLexer, CalcParser"]
    base["CalcPackBase<br/>generated on every build"]
    pack["CalcPack extends CalcPackBase<br/>generated, or yours for what JSON cannot say"]
    server["antlr4ide-lsp server<br/>loads the pack through<br/>META-INF/services and serves<br/>files that match its patterns"]
    grammar --> antlr --> parser
    grammar --> generator
    config --> generator --> base
    settings --> generator
    parser --> base --> pack --> server
```

With a `vscode { }` block in the build file, even an empty one, `assemble` also puts a VS Code extension together in
`build/antlr4ide/vscode/extension/`: a generated `package.json` with one language per pack, a language configuration
per pack, the server jar in `server/`, and the generic `extension.js` of `vscode-client`, which reads its commands,
settings and languages from that `package.json`. Its settings are all optional:

```kotlin
antlr4ide {
    vscode {
        publisher = "my-publisher"   // without it, the placeholder undefined-publisher and a warning
        displayName = "Calc"         // the project's name by default
        icon = file("icon.png")
    }
}
```

The language configuration holds comment markers, brackets and auto-closing pairs, in VS Code's own format. Every
build writes its guess to `build/antlr4ide/<id>/vscode/language-configuration.json`; your own
`src/main/antlr4ide/<id>/vscode/language-configuration.json` replaces it completely. Menus, commands and other features of your own go into a separate,
handwritten extension that names this one in `extensionDependencies`; it needs the real publisher.

`assemble` then packages that folder as `build/distributions/<project>-<version>.vsix` with
[vsce](https://github.com/microsoft/vscode-vsce), ready for `code --install-extension`. No Node needs to be
installed: the plug-in downloads Node from nodejs.org, checks it against the release's `SHASUMS256.txt`, and
installs vsce from a lock file in the plug-in jar, without install scripts. Both stay in
`~/.gradle/caches/antlr4ide-lsp/` for every later build, also with `--offline`. Publishing the `.vsix` is up to you.

The plug-in applies `java-library` and `antlr`, adds the pack API, the testkit and the generator at its own version,
and runs the tests on JUnit 5.

Highlighting is guessed from token names and literals, definitions and references from rule names (such as `*Decl`
and `*Ref`). Every build writes the guesses to `build/antlr4ide/<id>/highlighting.json` and `navigation.json`, even
when you have your own. A file of the same
name in `src/main/antlr4ide/<id>/` replaces the generated one completely; nothing is merged, so a token your
`highlighting.json` leaves out is not highlighted. The build fails if a file names a rule, token, highlight or kind
that does not exist. While you have your own `navigation.json`, the build prints the guesses it leaves out, such as
for a rule added to the grammar since.

```json
{
  "definitions": [
    { "rule": "letDecl", "name": "ID", "kind": "variable" }
  ],
  "references": [
    { "rule": "varRef", "name": "ID", "to": ["variable"] }
  ]
}
```

A definition can also take `"namePattern"`, a regular expression whose first group picks the name out of the token's
text, and `"each": true`, for a rule whose every name token is a name of its own. `highlighting.json` maps a token name
or literal to one of `keyword`, `name`, `string`, `number`, `comment`, `operator`, `function` and `type`, such as
`{"'let'": "keyword", "ID": "name"}`.

Any file below `src/test/antlr4ide/<folder>/` that matches the pack's file patterns is a test example; folders only
sort, at any depth. A file named like an example plus one of these endings says what is checked, and other files are
ignored:

| Ending | Checks |
| --- | --- |
| none | The example parses without syntax errors |
| `.errors.json` | It has exactly these syntax errors: `[{"line": 2, "column": 1, "message": "missing '='"}]`, where `message` is optional and matches part of the message |
| `.tokens.json` | Its tokens, compared as JSON: one entry per token, `{"type": "NAME", "text": "a", "line": 1, "column": 1}`, with `"channel"` for tokens off the default channel, without EOF |
| `.tree` | Its parse tree from the start rule: one node per line, indented two spaces per level, a rule by its name and a token as `TYPE 'text'` |
| `.highlight` | Its highlighting, one token per line: `line:column type text` |
| `.outline` | Its outline, one symbol per line, indented two spaces per level: `name kind line:column` |
| `.completion.json` | What must and must not be offered at each caret marker `‸` |
| `.navigation.json` | Where go to definition leads and which references are found at each caret marker |

An example with a `.completion.json` or `.navigation.json` is half-typed: its caret markers are removed before parsing,
and its syntax errors are checked only if it has an `.errors.json`. Warnings are never checked. Each test run empties
`build/antlr4ide/actual/` and writes each example's actual errors (where it has any), tokens, parse tree, highlighting
and outline there, under the same paths as the examples. To keep a result, copy it next to its example; completion and
navigation expectations are written by hand. Nothing writes into `src/test/`. A pack without examples has no tests,
and the build prints the number of examples of each pack.

The plug-in runs the generator through its internal command line, which [docs/Generator.md](docs/Generator.md)
describes. It is not a supported way to use the generator on its own.

The plug-in and the artifacts it adds are published with the first release. Until then they
exist only in this repository, whose own packs are built with the plug-in from `gradle-plugin/`, included in
`settings.gradle.kts`.

## Licence

MIT, see LICENSE. Core contains a port of antlr4-c3, also MIT, and `antlr4-grammar-lsp` builds on the ANTLR 4 grammar from grammars-v4, under a BSD licence. The kernel grammars and test files of `kefax-lsp` come from kefax, by the same author, and are MIT here as well. See THIRD-PARTY-NOTICES.
