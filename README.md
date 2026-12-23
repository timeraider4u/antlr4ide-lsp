# antlr4ide-lsp

Turns an ANTLR 4 grammar into editor support for any editor that speaks the Language Server Protocol.

## Modules

| Folder | Artifact | Contents |
| --- | --- | --- |
| `pack-api/` | `antlr4ide-lsp-pack-api` | The interface a language pack implements |
| `core/` | `antlr4ide-lsp-core` | The server: protocol, documents, common features |
| `testkit/` | `antlr4ide-lsp-testkit` | Test suites for packs, one JUnit 5 test per example file |
| `vscode/` | `antlr4ide-lsp-vscode` | VS Code extension that starts the server |
| `kefax-pack-dotconfig/` | not published | Pack for Linux kernel `.config` files. It belongs to kefax and moves there later |

The server offers syntax errors, highlighting, outline and completion for every pack.

## Build

Any Java 17 or newer starts the build. Gradle downloads Java 25 if it is missing.

```sh
./gradlew build                  # compile and test every Java module
./gradlew :vscode:copyServer     # copy the server jars into vscode/server
cd vscode && npm ci && npm test && npm run package
```

`npm run test:e2e` starts VS Code with the extension and checks that it connects to the server. It needs Java 25 in `JAVA_HOME` or on the `PATH`, and `VSCODE_EXECUTABLE` can point at an installed VS Code.

## Licence

MIT, see LICENSE. Core contains a port of antlr4-c3, also MIT, see THIRD-PARTY-NOTICES.
