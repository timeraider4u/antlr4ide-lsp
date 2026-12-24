// Runs inside VS Code. Phase 1 is done when VS Code shows a syntax error and completes a value
// in a kernel .config file; phase 2 when VS Code jumps from a rule reference to its definition
// in the official C grammar. Phase 3 adds one check per new pack: Kbuild and kernel .cmd files.
import * as assert from "node:assert/strict";
import * as path from "node:path";
import * as vscode from "vscode";
import type { ClientApi } from "antlr4ide-lsp-vscode-client";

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
  const extension = vscode.extensions.getExtension<ClientApi>(EXTENSION_ID);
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
    "vscode.executeCompletionItemProvider",
    uri,
    new vscode.Position(6, 15),
  );
  const labels = completions.items
    .map((item) => (typeof item.label === "string" ? item.label : item.label.label))
    .toSorted();
  for (const value of ["m", "n", "y"]) {
    assert.ok(labels.includes(value), `${value} not offered: ${JSON.stringify(labels)}`);
  }
  console.log(`Completion after CONFIG_EXT4_FS=: ${labels.filter((l) => l.length === 1).join(", ")}`);

  // Outline and highlighting come from the same server.
  const symbols = await vscode.commands.executeCommand<vscode.DocumentSymbol[]>(
    "vscode.executeDocumentSymbolProvider",
    uri,
  );
  assert.deepEqual(
    symbols.map((s) => s.name),
    ["CONFIG_LOCALVERSION", "CONFIG_COMPILE_TEST", "CONFIG_BTRFS_FS", "CONFIG_EXT4_FS"],
  );
  const tokens = await vscode.commands.executeCommand<vscode.SemanticTokens>(
    "vscode.provideDocumentSemanticTokens",
    uri,
  );
  assert.ok(tokens && tokens.data.length > 0, "no semantic tokens");
  console.log(`Outline: ${symbols.length} symbols, highlighting: ${tokens.data.length / 5} tokens`);

  await checkGrammar(folder);
  await checkKbuild(folder);
  await checkCmdargs(folder);
}

async function checkGrammar(folder: string): Promise<void> {
  const uri = vscode.Uri.file(path.join(folder, "grammars", "CParser.g4"));
  const document = await vscode.workspace.openTextDocument(uri);
  await vscode.window.showTextDocument(document);
  assert.equal(document.languageId, "antlr4");

  // compilationUnit : translationUnit? EOF ;  ->  translationUnit : externalDeclaration+ ;
  const text = document.getText();
  const use = document.positionAt(
    text.search(/compilationUnit\s*:\s*translationUnit/) +
      text.slice(text.search(/compilationUnit\s*:\s*translationUnit/)).indexOf("translationUnit") +
      2,
  );
  const definitionLine = document.positionAt(text.search(/^translationUnit\b/m)).line;
  const found = await vscode.commands.executeCommand<(vscode.Location | vscode.LocationLink)[]>(
    "vscode.executeDefinitionProvider",
    uri,
    use,
  );
  assert.ok(found.length > 0, "no definition found");
  const target = "targetRange" in found[0] ? found[0].targetRange : found[0].range;
  assert.equal(target.start.line, definitionLine);
  console.log(`Definition of translationUnit (line ${use.line + 1}): line ${target.start.line + 1}`);

  const references = await vscode.commands.executeCommand<vscode.Location[]>(
    "vscode.executeReferenceProvider",
    uri,
    use,
  );
  assert.ok(references.length >= 2, `too few references: ${references.length}`);
  const rename = await vscode.commands.executeCommand<vscode.WorkspaceEdit>(
    "vscode.executeDocumentRenameProvider",
    uri,
    use,
    "unit",
  );
  assert.equal(rename.get(uri).length, references.length);
  console.log(`References: ${references.length}, rename edits: ${rename.get(uri).length}`);

  const diagnostics = vscode.languages.getDiagnostics(uri);
  assert.equal(diagnostics.length, 0, `CParser.g4 has errors: ${JSON.stringify(diagnostics.map((d) => d.message))}`);
}

/** Opens a file in the workspace and checks which language VS Code gave it. */
async function open(folder: string, file: string, languageId: string): Promise<vscode.TextDocument> {
  const uri = vscode.Uri.file(path.join(folder, file));
  const document = await vscode.workspace.openTextDocument(uri);
  await vscode.window.showTextDocument(document);
  assert.equal(document.languageId, languageId);
  return document;
}

/** The outline's names, once the server has parsed the file. */
async function outline(uri: vscode.Uri, timeoutMs = 20_000): Promise<string[]> {
  const end = Date.now() + timeoutMs;
  while (Date.now() < end) {
    const symbols = await vscode.commands.executeCommand<vscode.DocumentSymbol[] | undefined>(
      "vscode.executeDocumentSymbolProvider",
      uri,
    );
    if (symbols && symbols.length > 0) {
      return symbols.map((s) => s.name);
    }
    await new Promise((resolve) => setTimeout(resolve, 200));
  }
  throw new Error(`Timed out waiting for the outline of ${uri.fsPath}`);
}

async function checkKbuild(folder: string): Promise<void> {
  const document = await open(folder, "linux/Kbuild", "kbuild");
  assert.deepEqual(await outline(document.uri), ["CFLAGS", "ccflags-y"]);
  // ccflags-y += $(CFLAGS) -DDEBUG  ->  CFLAGS = -O2
  const found = await vscode.commands.executeCommand<(vscode.Location | vscode.LocationLink)[]>(
    "vscode.executeDefinitionProvider",
    document.uri,
    new vscode.Position(1, 16),
  );
  assert.ok(found.length > 0, "no definition of CFLAGS found");
  const target = "targetRange" in found[0] ? found[0].targetRange : found[0].range;
  assert.equal(target.start.line, 0);
  assert.deepEqual(vscode.languages.getDiagnostics(document.uri), []);
  console.log("Kbuild: definition of CFLAGS on line 1, outline of 2 variables");
}

async function checkCmdargs(folder: string): Promise<void> {
  const document = await open(folder, "linux/.foo.o.cmd", "cmdargs");
  assert.deepEqual(await outline(document.uri), ["foo.o", "foo2.o", "bar.o", "foobar.o", "baz.o"]);
  assert.deepEqual(vscode.languages.getDiagnostics(document.uri), []);
  console.log("Kernel .cmd file: outline of 5 targets and variables");
}
