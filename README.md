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
| `vscode-client/` | `antlr4ide-lsp-vscode-client` (npm) | Library for VS Code extensions: finds Java, starts the server, adds the commands and settings |
| `vscode/` | `antlr4ide-lsp-vscode` | VS Code extension for every pack in this repository, on `vscode-client` |
| `pack-antlr4/` | `antlr4ide-lsp-pack-antlr4` | Pack for ANTLR 4 grammars (`.g4`), on the grammar from grammars-v4 |
| `kefax-pack-dotconfig/` | not published | Pack for Linux kernel `.config` files. It belongs to kefax and moves there later |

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

## Licence

MIT, see LICENSE. Core contains a port of antlr4-c3, also MIT, and the `.g4` pack builds on the ANTLR 4 grammar from grammars-v4, under a BSD licence; see THIRD-PARTY-NOTICES.
