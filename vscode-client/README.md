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

`src/extension.ts` is such an extension for every language server: it reads the prefix and name from the
`"antlr4ide"` field of its own `package.json`, and the languages from `contributes.languages`. `npm run bundle` bundles
it with this library into `dist/bundle/extension.js`, which the Gradle plug-in `io.github.antlr4ide.lsp` puts into
every extension it builds, next to a generated `package.json`.

For `./gradlew runVsCode` the plug-in adds `antlr4ide-dev.json` to the extension, naming the build's server jar
relative to the extension: `{ "serverJar": "../../libs/<project>-server.jar" }`. The client then starts a copy of
that jar instead of `server/`, so a build can replace it, restarts the server when a build has replaced it, and
offers to reload the window when `package.json` changes.

## Build

```sh
npm ci
npm test          # unit tests of the Java lookup, the client and the generic extension
npm run build     # writes dist/
npm run bundle    # writes dist/bundle/extension.js, the generic extension
```

MIT, see LICENSE.
