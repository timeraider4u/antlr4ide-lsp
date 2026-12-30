import assert from "node:assert/strict";
import { chmodSync, mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import * as path from "node:path";
import { afterEach, beforeEach, test } from "node:test";
import type * as vscode from "vscode";
import * as client from "../src/index";
import { reset, state, until } from "./fakes/state";

// The real Java lookup runs against fake installations: bin/java prints a version, as java.test.ts.
const root = mkdtempSync(path.join(tmpdir(), "antlr4ide-client-"));
function fakeJava(name: string, version: string): string {
  const home = path.join(root, name);
  mkdirSync(path.join(home, "bin"), { recursive: true });
  writeFileSync(path.join(home, "bin", "java"), `#!/bin/sh\necho 'openjdk version "${version}"' >&2\n`);
  chmodSync(path.join(home, "bin", "java"), 0o755);
  return home;
}
const java25 = fakeJava("jdk25", "25.0.1");
const emptyPath = mkdtempSync(path.join(tmpdir(), "antlr4ide-empty-"));

const options = { prefix: "kbuild", name: "kbuild-vscode", languages: ["kbuild", "cmdargs"] };
const skip = process.platform === "win32";
const savedEnv = { JAVA_HOME: process.env.JAVA_HOME, PATH: process.env.PATH };

function context(): vscode.ExtensionContext {
  return {
    subscriptions: [],
    extensionPath: "/extension",
    asAbsolutePath: (p: string) => path.join("/extension", p),
  } as unknown as vscode.ExtensionContext;
}

beforeEach(() => {
  reset();
  // Only the fake installations count, not a Java on this machine.
  process.env.JAVA_HOME = "";
  process.env.PATH = emptyPath;
});

afterEach(async () => {
  await client.deactivate();
  process.env.JAVA_HOME = savedEnv.JAVA_HOME;
  process.env.PATH = savedEnv.PATH;
});

test("starts the server jars with the Java from the setting", { skip }, async () => {
  state.settings.set("kbuild", java25);
  const api = await client.activate(context(), options);

  assert.equal(state.clients.length, 1);
  const started = state.clients[0];
  assert.equal(started.id, "kbuild");
  assert.equal(started.name, "kbuild-vscode");
  assert.equal(started.serverOptions.command, path.join(java25, "bin", "java"));
  assert.deepEqual(started.serverOptions.args, [
    "-cp",
    path.join("/extension", "server", "*"),
    "io.github.antlr4ide.lsp.core.ServerLauncher",
  ]);
  assert.deepEqual(started.clientOptions.documentSelector, [{ language: "kbuild" }, { language: "cmdargs" }]);
  assert.deepEqual(api.serverInfo(), { name: "antlr4ide-lsp", version: "1.2.3" });
  assert.equal(api.packageJsonChanged(), false, "outside the development mode");
  assert.match(state.log[0], /^info: Using Java 25 from kbuild\.java\.home: /);
  assert.equal(state.log[1], "info: Connected to antlr4ide-lsp 1.2.3");
});

test("adds the commands under the prefix", { skip }, async () => {
  state.settings.set("kbuild", java25);
  await client.activate(context(), options);
  assert.deepEqual([...state.commands.keys()], ["kbuild.restartServer", "kbuild.showOutput"]);

  await state.commands.get("kbuild.showOutput")?.();
  assert.equal(state.shown, 1);

  await state.commands.get("kbuild.restartServer")?.();
  assert.equal(state.clients.length, 2);
  assert.ok(state.clients[0].stopped, "the first server is stopped");
  assert.ok(state.clients[1].running, "a new server runs");
});

test("restarts when the java.home setting changes, and only then", { skip }, async () => {
  state.settings.set("kbuild", java25);
  await client.activate(context(), options);
  const [listener] = state.configurationListeners;

  listener({ affectsConfiguration: (section) => section === "editor.fontSize" });
  listener({ affectsConfiguration: (section) => section === "kbuild.java.home" });
  await until("the restart", () => state.clients.length === 2 && state.clients[1].running);
  assert.equal(state.clients.length, 2, "only the java.home change restarts");
});

test("without Java, says so and offers the setting", { skip }, async () => {
  state.nextChoice = "Open Settings";
  const api = await client.activate(context(), options);
  await until("the settings to open", () => state.executed.length > 0);

  assert.equal(state.clients.length, 0);
  assert.equal(api.serverInfo(), undefined);
  assert.equal(state.errorMessages.length, 1);
  assert.match(state.errorMessages[0], /^kbuild-vscode: .*kbuild\.java\.home/);
  assert.match(state.log[0], /^error: /);
  assert.deepEqual(state.executed, [["workbench.action.openSettings", "kbuild.java.home"]]);
});

test("without Java, a dismissed message opens nothing", { skip }, async () => {
  await client.activate(context(), options);
  // The message is shown during activation; its answer comes back in the same tick.
  await new Promise((resolve) => setTimeout(resolve, 10));
  assert.equal(state.errorMessages.length, 1);
  assert.deepEqual(state.executed, []);
});

test("a server that fails to start is reported", { skip }, async () => {
  state.settings.set("kbuild", java25);
  state.startFails = true;
  const api = await client.activate(context(), options);

  assert.equal(api.serverInfo(), undefined);
  assert.equal(state.log.at(-1), "error: The language server failed to start: Error: exit code 1");
  assert.deepEqual(state.errorMessages, [
    "kbuild-vscode: the language server failed to start. See the output for details.",
  ]);
});

test("deactivate stops the server", { skip }, async () => {
  state.settings.set("kbuild", java25);
  await client.activate(context(), options);
  await client.deactivate();
  assert.ok(state.clients[0].stopped);
  // A second call has nothing left to stop.
  await client.deactivate();
});
