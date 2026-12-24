// Finds the Java runtime that starts the language server (decision 11):
// the extension's java.home setting, then JAVA_HOME, then java on the PATH.
import { execFile } from "node:child_process";
import { existsSync } from "node:fs";
import * as path from "node:path";

export const REQUIRED_JAVA = 25;

export interface JavaRuntime {
  executable: string;
  version: number;
  source: string;
}

export interface JavaSearch {
  /** The full name of the java.home setting, such as antlr4ide.java.home, for messages. */
  settingName: string;
  /** Its value, possibly empty. */
  setting?: string;
  env: NodeJS.ProcessEnv;
  platform: NodeJS.Platform;
}

export class JavaNotFoundError extends Error {}

export async function findJava(search: JavaSearch): Promise<JavaRuntime> {
  const exe = search.platform === "win32" ? "java.exe" : "java";
  const rejected: string[] = [];

  // A folder the user chose is used or reported, never skipped.
  const setting = search.setting?.trim();
  if (setting) {
    const executable = path.join(setting, "bin", exe);
    if (!existsSync(executable)) {
      throw new JavaNotFoundError(
        `The setting ${search.settingName} is "${setting}", but ${executable} does not exist.`,
      );
    }
    const version = await javaVersion(executable);
    if (version < REQUIRED_JAVA) {
      throw new JavaNotFoundError(
        `The setting ${search.settingName} points to Java ${version}, but the language server needs Java ${REQUIRED_JAVA} or newer.`,
      );
    }
    return { executable, version, source: search.settingName };
  }

  const candidates: { executable: string; source: string }[] = [];
  const javaHome = search.env.JAVA_HOME?.trim();
  if (javaHome) {
    candidates.push({ executable: path.join(javaHome, "bin", exe), source: "JAVA_HOME" });
  }
  const onPath = findOnPath(exe, search);
  if (onPath) {
    candidates.push({ executable: onPath, source: "PATH" });
  }

  for (const candidate of candidates) {
    if (!existsSync(candidate.executable)) {
      rejected.push(`${candidate.source}: ${candidate.executable} does not exist`);
      continue;
    }
    try {
      const version = await javaVersion(candidate.executable);
      if (version >= REQUIRED_JAVA) {
        return { ...candidate, version };
      }
      rejected.push(`${candidate.source}: ${candidate.executable} is Java ${version}`);
    } catch (e) {
      rejected.push(
        `${candidate.source}: ${candidate.executable} failed: ${e instanceof Error ? e.message : String(e)}`,
      );
    }
  }

  const found = rejected.length > 0 ? ` Found: ${rejected.join("; ")}.` : " None was found.";
  throw new JavaNotFoundError(
    `The language server needs Java ${REQUIRED_JAVA} or newer.${found} ` +
      `Install it, then set ${search.settingName} or JAVA_HOME to its folder.`,
  );
}

function findOnPath(exe: string, search: JavaSearch): string | undefined {
  const pathVar = search.env.PATH ?? search.env.Path ?? "";
  const separator = search.platform === "win32" ? ";" : ":";
  for (const dir of pathVar.split(separator)) {
    if (dir && existsSync(path.join(dir, exe))) {
      return path.join(dir, exe);
    }
  }
  return undefined;
}

/** The major version, from the output of java -version: "25.0.1", "1.8.0_402", ... */
export function parseJavaVersion(output: string): number | undefined {
  const match = /version "(\d+)(?:\.(\d+))?/.exec(output);
  if (!match) {
    return undefined;
  }
  const major = Number(match[1]);
  return major === 1 && match[2] ? Number(match[2]) : major;
}

function javaVersion(executable: string): Promise<number> {
  return new Promise((resolve, reject) => {
    execFile(executable, ["-version"], { timeout: 10_000 }, (error, stdout, stderr) => {
      if (error) {
        reject(error);
        return;
      }
      const version = parseJavaVersion(stderr + stdout);
      if (version === undefined) {
        reject(new Error("cannot read its version"));
      } else {
        resolve(version);
      }
    });
  });
}
