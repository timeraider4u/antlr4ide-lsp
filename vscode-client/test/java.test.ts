import assert from "node:assert/strict";
import { chmodSync, mkdirSync, mkdtempSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import * as path from "node:path";
import { test } from "node:test";
import { findJava, JavaNotFoundError, parseJavaVersion } from "../src/java";

test("reads current and old version strings", () => {
  assert.equal(parseJavaVersion('openjdk version "25.0.1" 2025-10-21'), 25);
  assert.equal(parseJavaVersion('openjdk version "26-ea" 2026-03-17'), 26);
  assert.equal(parseJavaVersion('java version "1.8.0_402"'), 8);
  assert.equal(parseJavaVersion("garbage"), undefined);
});

// Fake installations: bin/java is a shell script that prints a version like the real one.
const root = mkdtempSync(path.join(tmpdir(), "antlr4ide-java-"));
function fakeJava(name: string, version: string): string {
  const home = path.join(root, name);
  mkdirSync(path.join(home, "bin"), { recursive: true });
  const exe = path.join(home, "bin", "java");
  writeFileSync(exe, `#!/bin/sh\necho 'openjdk version "${version}" 2026-01-01' >&2\n`);
  chmodSync(exe, 0o755);
  return home;
}
const java25 = fakeJava("jdk25", "25.0.1");
const java21 = fakeJava("jdk21", "21.0.5");
const java26 = fakeJava("jdk26", "26");
const platform = "linux" as const;

test("the setting comes first", { skip: process.platform === "win32" }, async () => {
  const java = await findJava({
    settingName: "antlr4ide.java.home",
    setting: java26,
    env: { JAVA_HOME: java25 },
    platform,
  });
  assert.equal(java.source, "antlr4ide.java.home");
  assert.equal(java.version, 26);
});

test("an old Java in the setting is an error, not skipped", { skip: process.platform === "win32" }, async () => {
  await assert.rejects(
    findJava({ settingName: "antlr4ide.java.home", setting: java21, env: { JAVA_HOME: java25 }, platform }),
    JavaNotFoundError,
  );
});

test("a missing folder in the setting is an error", { skip: process.platform === "win32" }, async () => {
  await assert.rejects(
    findJava({
      settingName: "antlr4ide.java.home",
      setting: path.join(root, "nope"),
      env: { JAVA_HOME: java25 },
      platform,
    }),
    /does not exist/,
  );
});

test("JAVA_HOME comes before PATH", { skip: process.platform === "win32" }, async () => {
  const java = await findJava({
    settingName: "antlr4ide.java.home",
    env: { JAVA_HOME: java25, PATH: path.join(java26, "bin") },
    platform,
  });
  assert.equal(java.source, "JAVA_HOME");
});

test("an old JAVA_HOME falls back to PATH", { skip: process.platform === "win32" }, async () => {
  const java = await findJava({
    settingName: "antlr4ide.java.home",
    env: { JAVA_HOME: java21, PATH: path.join(java25, "bin") },
    platform,
  });
  assert.equal(java.source, "PATH");
  assert.equal(java.version, 25);
});

test("nothing suitable gives a clear error", { skip: process.platform === "win32" }, async () => {
  await assert.rejects(
    findJava({ settingName: "antlr4ide.java.home", env: { JAVA_HOME: java21, PATH: "" }, platform }),
    (e: Error) =>
      e instanceof JavaNotFoundError && e.message.includes("Java 25 or newer") && e.message.includes("Java 21"),
  );
  await assert.rejects(findJava({ settingName: "antlr4ide.java.home", env: {}, platform }), /None was found/);
});
