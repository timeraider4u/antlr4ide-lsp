# antlr4ide-lsp-vscode-client

The shared part of a VS Code extension for antlr4ide-lsp language packs: it finds Java 25 or newer, starts the
server from the jars in the extension's `server/` folder, and adds a restart and an output command. An extension
only says which languages its packs serve:

```ts
import type * as vscode from "vscode";
import * as client from "antlr4ide-lsp-vscode-client";

export function activate(context: vscode.ExtensionContext): Promise<client.ClientApi> {
  return client.activate(context, { prefix: "kbuild", name: "kbuild-vscode", languages: ["kbuild"] });
}

export function deactivate(): Promise<void> {
  return client.deactivate();
}
```

With `prefix: "kbuild"` the commands are `kbuild.restartServer` and `kbuild.showOutput`, and the settings
`kbuild.java.home` and `kbuild.trace.server`; the extension's `package.json` contributes them. Java is looked for in
`<prefix>.java.home`, then `JAVA_HOME`, then on the `PATH`.

`antlr4ide-lsp-generator client vscode <config.antlr4ide.json>...` writes such an extension, `package.json` and
language configurations included.

## Build

```sh
npm ci
npm test          # unit tests of the Java lookup
npm run build     # writes dist/
```

MIT, see LICENSE.
