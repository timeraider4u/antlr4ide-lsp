// Runs inside VS Code, with the extension of build/antlr4ide/vscode-dev: the server starts from the
// jar in build/libs, and starts again when a build replaces that jar.
import * as assert from "node:assert/strict";
import * as fs from "node:fs";
import * as path from "node:path";
import * as vscode from "vscode";
import type { ClientApi } from "antlr4ide-lsp-vscode-client";

async function waitFor(what: string, done: () => boolean, timeoutMs = 30_000): Promise<void> {
  const end = Date.now() + timeoutMs;
  while (!done()) {
    if (Date.now() > end) {
      throw new Error(`Timed out waiting for ${what}`);
    }
    await new Promise((resolve) => setTimeout(resolve, 50));
  }
}

export async function run(): Promise<void> {
  const folder = process.env.ANTLR4IDE_DEV_EXTENSION ?? "";
  const id = process.env.ANTLR4IDE_DEV_ID ?? "";
  const extension = vscode.extensions.getExtension<ClientApi>(id);
  assert.ok(extension, `${id} is not loaded`);
  const api = await extension.activate();
  assert.equal(api.serverInfo()?.name, "antlr4ide-lsp", "the server runs");

  // What a build does: it writes the jar again.
  const devFile: unknown = JSON.parse(fs.readFileSync(path.join(folder, "antlr4ide-dev.json"), "utf8"));
  assert.ok(typeof devFile === "object" && devFile !== null && "serverJar" in devFile);
  assert.ok(typeof devFile.serverJar === "string");
  const jar = path.resolve(folder, devFile.serverJar);
  fs.writeFileSync(jar, fs.readFileSync(jar));
  await waitFor("the server to stop", () => api.serverInfo() === undefined);
  await waitFor("the server to start again", () => api.serverInfo() !== undefined);
  console.log(`The server restarted after a build replaced ${jar}`);
}
