// Runs inside VS Code. Phase 1 is done when VS Code shows a syntax error and completes a value
// in a kernel .config file.
import * as assert from "node:assert/strict";
import * as path from "node:path";
import * as vscode from "vscode";
import type { Antlr4ideApi } from "../../src/extension";

const EXTENSION_ID = "antlr4ide.antlr4ide-lsp-vscode";

async function waitFor<T>(what: string, poll: () => T | undefined, timeoutMs = 20_000): Promise<T> {
  const end = Date.now() + timeoutMs;
  while (Date.now() < end) {
    const value = poll();
    if (value !== undefined) {
      return value;
    }
    await new Promise((resolve) => setTimeout(resolve, 200));
  }
  throw new Error(`Timed out waiting for ${what}`);
}

export async function run(): Promise<void> {
  const extension = vscode.extensions.getExtension<Antlr4ideApi>(EXTENSION_ID);
  assert.ok(extension, `${EXTENSION_ID} is not installed`);
  const api = await extension.activate();
  const info = api.serverInfo();
  assert.equal(info?.name, "antlr4ide-lsp", `expected a connected server, got ${JSON.stringify(info)}`);
  console.log(`VS Code ${vscode.version} connected to ${info.name} ${info.version ?? ""}`);

  const folder = vscode.workspace.workspaceFolders?.[0]?.uri.fsPath;
  assert.ok(folder, "no workspace folder");
  const uri = vscode.Uri.file(path.join(folder, "linux", ".config"));
  const document = await vscode.workspace.openTextDocument(uri);
  await vscode.window.showTextDocument(document);
  assert.equal(document.languageId, "dotconfig");

  // A syntax error: "yes" is not a value.
  const diagnostics = await waitFor("diagnostics", () => {
    const found = vscode.languages.getDiagnostics(uri);
    return found.length > 0 ? found : undefined;
  });
  const yes = diagnostics.find((d) => d.range.start.line === 5);
  assert.ok(yes, `no error on line 6: ${JSON.stringify(diagnostics.map((d) => d.message))}`);
  assert.equal(yes.range.start.character, 16);
  assert.match(yes.message, /yes/);
  console.log(`Error on line 6: ${yes.message}`);

  // A value completes after CONFIG_EXT4_FS=.
  const completions = await vscode.commands.executeCommand<vscode.CompletionList>(
    "vscode.executeCompletionItemProvider", uri, new vscode.Position(6, 15));
  const labels = completions.items
    .map((item) => (typeof item.label === "string" ? item.label : item.label.label))
    .sort();
  for (const value of ["m", "n", "y"]) {
    assert.ok(labels.includes(value), `${value} not offered: ${JSON.stringify(labels)}`);
  }
  console.log(`Completion after CONFIG_EXT4_FS=: ${labels.filter((l) => l.length === 1).join(", ")}`);

  // Outline and highlighting come from the same server.
  const symbols = await vscode.commands.executeCommand<vscode.DocumentSymbol[]>(
    "vscode.executeDocumentSymbolProvider", uri);
  assert.deepEqual(symbols.map((s) => s.name),
    ["CONFIG_LOCALVERSION", "CONFIG_COMPILE_TEST", "CONFIG_BTRFS_FS", "CONFIG_EXT4_FS"]);
  const tokens = await vscode.commands.executeCommand<vscode.SemanticTokens>(
    "vscode.provideDocumentSemanticTokens", uri);
  assert.ok(tokens && tokens.data.length > 0, "no semantic tokens");
  console.log(`Outline: ${symbols.length} symbols, highlighting: ${tokens.data.length / 5} tokens`);
}
