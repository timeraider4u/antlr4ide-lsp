import assert from "node:assert/strict";
import { chmodSync, existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import * as path from "node:path";
import { afterEach, beforeEach, test } from "node:test";
import type * as vscode from "vscode";
import { copyJar, DEV_FILE, devServerJar, removeCopy, timing, watchFile } from "../src/dev";
import * as client from "../src/index";
import { reset, state, until } from "./fakes/state";

// Short enough for a test, long enough for the file system to tell two writes apart.
timing.pollMs = 20;
timing.settleMs = 60;

const root = mkdtempSync(path.join(tmpdir(), "antlr4ide-dev-"));
let n = 0;
function folder(): string {
  const dir = path.join(root, String(n++));
  mkdirSync(dir, { recursive: true });
  return dir;
}

/** A project's build folder as runVsCode leaves it: build/antlr4ide/vscode-dev and build/libs. */
function devBuild(withJar = true): { extension: string; jar: string } {
  const build = folder();
  const extension = path.join(build, "antlr4ide", "vscode-dev");
  mkdirSync(extension, { recursive: true });
  writeFileSync(path.join(extension, DEV_FILE), JSON.stringify({ serverJar: "../../libs/lang-server.jar" }));
  writeFileSync(path.join(extension, "package.json"), "{}");
  const jar = path.join(build, "libs", "lang-server.jar");
  if (withJar) {
    mkdirSync(path.dirname(jar), { recursive: true });
    writeFileSync(jar, "version 1");
  }
  return { extension, jar };
}

test("outside the development mode there is no dev file", () => {
  assert.equal(devServerJar(folder()), undefined);
});

test("the dev file names the jar relative to the extension", () => {
  const { extension, jar } = devBuild();
  assert.equal(devServerJar(extension), jar);
});

test("a dev file without a jar fails", () => {
  const dir = folder();
  writeFileSync(path.join(dir, DEV_FILE), "{}");
  assert.throws(() => devServerJar(dir), /has no "serverJar"/);
});

test("the copy is a new file, and removing it removes its folder", () => {
  const { jar } = devBuild();
  const first = copyJar(jar, "lang");
  const second = copyJar(jar, "lang");
  assert.notEqual(first, second);
  assert.equal(path.basename(first), "lang-server.jar");
  assert.equal(readFileSync(first, "utf8"), "version 1");
  removeCopy(first);
  assert.ok(!existsSync(path.dirname(first)));
  assert.ok(existsSync(second));
});

test("a watched file reports a change once it has settled, and not once it is gone", async () => {
  const file = path.join(folder(), "watched.jar");
  let changes = 0;
  const watcher = watchFile(file, () => changes++);
  try {
    writeFileSync(file, "1");
    await until("the new file", () => changes === 1);
    await new Promise((resolve) => setTimeout(resolve, 50));
    writeFileSync(file, "22");
    await until("the change", () => changes === 2);
    rmSync(file);
    await new Promise((resolve) => setTimeout(resolve, 4 * timing.settleMs));
    assert.equal(changes, 2, "a deleted file is no change");
  } finally {
    watcher.dispose();
  }
});

// The client in the development mode, with a fake Java as in index.test.ts.
const skip = process.platform === "win32";
const javaHome = folder();
mkdirSync(path.join(javaHome, "bin"));
writeFileSync(path.join(javaHome, "bin", "java"), `#!/bin/sh\necho 'openjdk version "25.0.1"' >&2\n`);
chmodSync(path.join(javaHome, "bin", "java"), 0o755);
const options = { prefix: "lang", name: "lang-lsp", languages: ["lang"] };

function context(extension: string): vscode.ExtensionContext {
  return {
    subscriptions: [],
    extensionPath: extension,
    asAbsolutePath: (p: string) => path.join(extension, p),
  } as unknown as vscode.ExtensionContext;
}

function classpath(index: number): string {
  return state.clients[index].serverOptions.args[1];
}

beforeEach(() => {
  reset();
  state.settings.set("lang", javaHome);
});

afterEach(async () => {
  await client.deactivate();
});

test("starts a copy of the build's server jar, and restarts when the build replaces it", { skip }, async () => {
  const { extension, jar } = devBuild();
  const ctx = context(extension);
  await client.activate(ctx, options);
  assert.equal(state.log[0], `info: Development mode: the server is ${jar}`);
  const first = classpath(0);
  assert.notEqual(first, jar);
  assert.equal(readFileSync(first, "utf8"), "version 1");

  writeFileSync(jar, "version 22");
  await until("the restart", () => state.clients.length === 2 && state.clients[1].running);
  assert.ok(state.clients[0].stopped);
  assert.ok(!existsSync(first), "the old copy is removed");
  assert.equal(readFileSync(classpath(1), "utf8"), "version 22");
  assert.ok(state.log.includes(`info: The build replaced ${jar}: restarting the server`));

  ctx.subscriptions.forEach((s) => void s.dispose());
  await client.deactivate();
  assert.ok(!existsSync(classpath(1)), "deactivate removes the copy");
});

test("without the jar, says so and starts once a build writes it", { skip }, async () => {
  const { extension, jar } = devBuild(false);
  const ctx = context(extension);
  await client.activate(ctx, options);
  assert.equal(state.clients.length, 0);
  assert.deepEqual(state.errorMessages, [
    `lang-lsp: there is no server jar ${jar}. The server starts once a build writes it.`,
  ]);

  mkdirSync(path.dirname(jar), { recursive: true });
  writeFileSync(jar, "version 1");
  await until("the start", () => state.clients.length === 1 && state.clients[0].running);
  ctx.subscriptions.forEach((s) => void s.dispose());
});

test("offers a reload when the build changes package.json", { skip }, async () => {
  const { extension } = devBuild();
  const ctx = context(extension);
  const api = await client.activate(ctx, options);
  assert.equal(api.packageJsonChanged(), false);
  state.nextChoice = "Reload Window";
  writeFileSync(path.join(extension, "package.json"), '{"version": "2"}');
  await until("the reload", () => state.executed.length === 1);
  assert.equal(api.packageJsonChanged(), true);
  assert.ok(state.log.includes("info: The build changed package.json: offering a reload"));
  assert.deepEqual(state.infoMessages, ["lang-lsp: the build changed package.json. Reload the window to use it."]);
  assert.deepEqual(state.executed, [["workbench.action.reloadWindow"]]);

  state.nextChoice = undefined;
  writeFileSync(path.join(extension, "package.json"), '{"version": "33"}');
  await until("the second offer", () => state.infoMessages.length === 2);
  await new Promise((resolve) => setTimeout(resolve, 10));
  assert.equal(state.executed.length, 1, "a dismissed offer reloads nothing");
  ctx.subscriptions.forEach((s) => void s.dispose());
});
