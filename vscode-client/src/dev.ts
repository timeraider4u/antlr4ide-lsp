// The development mode of ./gradlew runVsCode. The Gradle plug-in writes an unpacked extension to
// build/antlr4ide/vscode-dev/ with a file antlr4ide-dev.json that names the server jar in
// build/libs/. The extension then starts a copy of that jar, so that a build can replace it (also
// on Windows, which locks a jar while Java runs it), restarts the server when a build replaces it,
// and offers a reload when package.json changes: ./gradlew build --continuous keeps the window
// current.
import * as fs from "node:fs";
import * as os from "node:os";
import * as path from "node:path";

/** The file in the extension's folder that turns the development mode on. */
export const DEV_FILE = "antlr4ide-dev.json";

/** How often the files are looked at, and how long a changed jar must stay as it is. */
export const timing = { pollMs: 1_000, settleMs: 1_500 };

/**
 * The server jar of the development mode, as an absolute path, or undefined outside it. The dev file
 * names it relative to the extension's folder: { "serverJar": "../../libs/<name>-server.jar" }.
 */
export function devServerJar(extensionDir: string): string | undefined {
  let text;
  try {
    text = fs.readFileSync(path.join(extensionDir, DEV_FILE), "utf8");
  } catch {
    return undefined;
  }
  const parsed: unknown = JSON.parse(text);
  const jar = typeof parsed === "object" && parsed !== null && "serverJar" in parsed ? parsed.serverJar : undefined;
  if (typeof jar !== "string" || jar === "") {
    throw new Error(`${DEV_FILE} has no "serverJar"`);
  }
  return path.resolve(extensionDir, jar);
}

/** Copies the jar into a new temporary folder and returns the copy. */
export function copyJar(jar: string, prefix: string): string {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), `${prefix}-server-`));
  const copy = path.join(dir, path.basename(jar));
  fs.copyFileSync(jar, copy);
  return copy;
}

/** Deletes a copy that copyJar made, with its folder. */
export function removeCopy(copy: string): void {
  // A server that has only just stopped may still hold the file on Windows: the folder is temporary.
  fs.rmSync(path.dirname(copy), { recursive: true, force: true, maxRetries: 3 });
}

/**
 * Calls onChange once a file has changed, or appeared, and then stayed as it is for
 * timing.settleMs. A file that disappears waits for its next version. Polling, unlike a watcher on
 * the folder, survives a clean build deleting the folder.
 */
export function watchFile(file: string, onChange: () => void): { dispose(): void } {
  let timer: NodeJS.Timeout | undefined;
  const listener = (current: fs.Stats, previous: fs.Stats): void => {
    if (current.mtimeMs === previous.mtimeMs && current.size === previous.size) {
      return;
    }
    clearTimeout(timer);
    timer = current.mtimeMs === 0 ? undefined : setTimeout(onChange, timing.settleMs);
  };
  fs.watchFile(file, { interval: timing.pollMs, persistent: false }, listener);
  return {
    dispose(): void {
      clearTimeout(timer);
      fs.unwatchFile(file, listener);
    },
  };
}
