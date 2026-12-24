# antlr4ide-lsp for VS Code

Starts the antlr4ide-lsp language server, which gives editor support for languages defined by ANTLR 4 grammars: ANTLR 4 grammars (`.g4`), and Linux kernel `.config`, `Kbuild` and `.cmd` files.

## Requirements

Java 25 or newer. The extension looks for it in this order:

1. the setting `antlr4ide.java.home`
2. the environment variable `JAVA_HOME`
3. `java` on the `PATH`

## Build

```sh
../gradlew :vscode:copyServer   # copies the server jars into server/
(cd ../vscode-client && npm ci && npm run build)
npm ci
npm run package                 # writes dist/antlr4ide-lsp-vscode.vsix
```

For development, open this folder in VS Code and press F5 after `npm run compile`.

MIT, see LICENSE.
