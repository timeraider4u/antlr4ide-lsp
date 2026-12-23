// Runs inside VS Code: the extension must start the server and connect to it.
import * as vscode from "vscode";
import type { Antlr4ideApi } from "../../src/extension";

const EXTENSION_ID = "antlr4ide.antlr4ide-lsp-vscode";

export async function run(): Promise<void> {
  const extension = vscode.extensions.getExtension<Antlr4ideApi>(EXTENSION_ID);
  if (!extension) {
    throw new Error(`${EXTENSION_ID} is not installed`);
  }
  const api = await extension.activate();
  const info = api.serverInfo();
  if (info?.name !== "antlr4ide-lsp") {
    throw new Error(`Expected a connected antlr4ide-lsp server, got ${JSON.stringify(info)}`);
  }
  console.log(`VS Code ${vscode.version} connected to ${info.name} ${info.version ?? ""}`);
}
