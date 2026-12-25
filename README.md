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
| `generator/` | `antlr4ide-lsp-generator` | Creates a pack from `.g4` grammars and a config file, and editor clients for packs |
| `gradle-plugin/` | `io.github.antlr4ide.language`, `io.github.antlr4ide.pack` (Gradle plug-ins) | Build a language server from one folder of grammars per pack, or a single pack, with the generator |
| `vscode-client/` | `antlr4ide-lsp-vscode-client` (npm) | Library for VS Code extensions: finds Java, starts the server, adds the commands and settings |
| `vscode/` | `antlr4ide-lsp-vscode` | VS Code extension for every pack in this repository, on `vscode-client` |
| `pack-antlr4/` | `antlr4ide-lsp-pack-antlr4` | Pack for ANTLR 4 grammars (`.g4`), on the grammar from grammars-v4 |
| `kefax-lsp/` | not published | The kefax language server: packs for Linux kernel `.config`, `Kbuild` and `.cmd` files (the saved compiler command lines), in one runnable jar |

`kefax-lsp` belongs to [kefax](https://github.com/timeraider4u/kefax) and moves there later. It is built with
`io.github.antlr4ide.language`: one folder of `src/main/antlr` per pack (`dotconfig`, `kbuild`, `cmdargs`), with their
suites in `src/test/suites/<pack>/`. `./gradlew :kefax-lsp:assemble` builds `kefax-lsp/build/libs/kefax-lsp-server.jar`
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
checks that `vscode/package.json` has one language per pack, with the file patterns of the pack's config file.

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

## Make a language server

A language server is one project with the Gradle plug-in `io.github.antlr4ide.language`. Its whole build file:

```kotlin
plugins {
    id("io.github.antlr4ide.language") version "0.1.0"
}

repositories {
    mavenCentral()
}

group = "com.example" // the packs' Java package is the group plus the folder's name
```

Each folder of `src/main/antlr` with `.g4` grammars is one pack, such as `src/main/antlr/calc/CalcLexer.g4` and
`CalcParser.g4`. A build with no folders builds an empty server. The first build after a folder is added writes its
config file, `calc/Calc.antlr4ide.json`, with the guesses; the build never overwrites it. On CI (`CI` set) a written
config file is a warning: commit it. Every build generates the rest into `build/`:

- the lexer and parser (`generate<Pack>GrammarSource`), in the grammar's `@header` package, or else in
  `<group>.<folder>`;
- `<Id>PackBase` and an empty `<Id>Pack` extending it, and the guesses (`antlr4ideGenerate<Pack>`);
- the `META-INF/services` entry for every pack;
- a JUnit test class, `<Id>PackTest`, that runs the examples in `src/test/suites/<folder>/`.

Your own `<Id>Pack.java` in `src/main/java`, or `<Id>PackTest.java` in `src/test/java`, in the same package, replaces
the generated one. `assemble`, and so `build`, also writes `build/libs/<project>-server.jar`, the core and every pack in
one runnable jar. The project's tests find it in the system property `antlr4ide.serverJar`.

## Make a language pack

A single pack, to publish on its own, is a `.g4` grammar plus a small config file, `<Name>.antlr4ide.json`, in
`src/main/antlr`. The Gradle plug-in `io.github.antlr4ide.pack` builds the rest. A pack's whole build file:

```kotlin
plugins {
    id("io.github.antlr4ide.pack") version "0.1.0"
}

repositories {
    mavenCentral()
}

antlr4ide {                          // all optional
    packageName = "com.example.calc" // when the grammars have no @header package
    server = true                    // assemble also builds build/libs/<project>-server.jar
    clients = listOf("vscode")       // editor clients for antlr4ideScaffold to write
}
```

How the parts fit together, from the files you write (left) to the server that uses the pack:

```mermaid
flowchart LR
    grammar["CalcLexer.g4<br/>CalcParser.g4"]
    config["Calc.antlr4ide.json<br/>id, file patterns, start rule,<br/>definitions, references"]
    antlr["ANTLR<br/>generateGrammarSource"]
    generator["generator<br/>antlr4ideGenerate"]
    parser["CalcLexer, CalcParser"]
    base["CalcPackBase<br/>generated on every build"]
    pack["CalcPack extends CalcPackBase<br/>yours, for what JSON cannot say"]
    server["antlr4ide-lsp server<br/>loads the pack through<br/>META-INF/services and serves<br/>files that match its patterns"]
    grammar --> antlr --> parser
    grammar --> generator
    config --> generator --> base
    parser --> base --> pack --> server
```

The plug-in applies `java-library` and `antlr`, adds the pack API, the testkit and the generator at its own version,
and runs the tests on JUnit 5. Two tasks run the generator:

- `antlr4ideGenerate` writes `<Id>PackBase` from the grammars and the config file, and the guessed definitions and
  references to `build/antlr4ide/<id>.guesses.json`. It runs on every build, so a change to the grammar or the config
  file is picked up without editing anything.
- `gradle antlr4ideScaffold` writes what people edit, only where it is missing: the config file, the pack class, its
  service entry, the test class, an empty first suite and the clients. `gradle antlr4ideScaffold --force` overwrites
  them, for that run only. The plug-in never runs the scaffold by itself and has no `antlr4ide` setting for force, so
  no build wipes edited files. Forcing it for every run (`tasks.antlr4ideScaffold { force = true }`) is possible, but
  it brings nothing up to date that `antlr4ideGenerate` does not already: it only resets these files to their first
  guess, without the hand-written definitions and references.

The config file names the language's id, file patterns and start rule. Highlighting is guessed from token names and
literals; the file lists only exceptions. Definitions and references are guessed from rule names (such as `*Decl` and
`*Ref`) while the file says `"definitions": null` and `"references": null`, as a new config file does. A list, `[]`
included, is used as written: copy the entries from the guesses file and correct them. A missing key counts as `null`,
with a warning. Once a list is written, the build prints the guesses it leaves out, such as for a rule added to the
grammar since.

The generator also runs on its own, without Gradle:

```sh
./gradlew :generator:installDist
gen=generator/build/install/antlr4ide-lsp-generator/bin/antlr4ide-lsp-generator

$gen scaffold --dir my-pack MyLexer.g4 MyParser.g4   # once: config file, pack class, build file, test class
$gen generate --explain --out build/gen my-pack/src/main/antlr/*.g4   # what the pack does, guesses included
$gen generate --write-config --out build/gen My.g4   # writes My.antlr4ide.json first if it is missing
$gen client vscode --dir my-vscode my-pack/src/main/antlr/My.antlr4ide.json   # a VS Code extension for it
```

Files written by `scaffold` and `client` are skipped when they exist, unless `--force` is given.

The plug-in and the artifacts it adds are published with the first release (phase 7 of the plan). Until then they
exist only in this repository, whose own packs are built with the plug-in from `gradle-plugin/`, included in
`settings.gradle.kts`.

## Licence

MIT, see LICENSE. Core contains a port of antlr4-c3, also MIT, and the `.g4` pack builds on the ANTLR 4 grammar from grammars-v4, under a BSD licence. The kernel grammars and test files of `kefax-lsp` come from kefax, by the same author, and are MIT here as well. See THIRD-PARTY-NOTICES.
