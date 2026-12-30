// Checks that VS Code installs a .vsix that the Gradle plug-in packaged with vsce:
//   node dist/test/install.js <file.vsix> <publisher.name>
// VSCODE_EXECUTABLE selects an installed VS Code; otherwise the latest stable is downloaded. The
// extension goes into new extensions and user data folders, so no installed extension is touched.
import { execFileSync } from "node:child_process";
import * as fs from "node:fs";
import * as os from "node:os";
import * as path from "node:path";
import { downloadAndUnzipVSCode, resolveCliArgsFromVSCodeExecutablePath } from "@vscode/test-electron";

async function main(): Promise<void> {
  const [vsix, id] = process.argv.slice(2);
  if (!vsix || !id) {
    throw new Error("usage: install.js <file.vsix> <publisher.name>");
  }
  const executable = process.env.VSCODE_EXECUTABLE || (await downloadAndUnzipVSCode());
  const profile = fs.mkdtempSync(path.join(os.tmpdir(), "antlr4ide-vsix-"));
  // Without the profile arguments of test-electron: this check brings its own folders.
  const [cli, ...args] = resolveCliArgsFromVSCodeExecutablePath(executable, { reuseMachineInstall: true });
  const folders = [
    `--extensions-dir=${path.join(profile, "extensions")}`,
    `--user-data-dir=${path.join(profile, "user-data")}`,
  ];
  const code = (...more: string[]): string => execFileSync(cli, [...args, ...folders, ...more], { encoding: "utf8" });
  try {
    code("--install-extension", path.resolve(vsix));
    const installed = code("--list-extensions").split(/\r?\n/);
    if (!installed.includes(id)) {
      throw new Error(`${id} is not installed; VS Code lists ${JSON.stringify(installed)}`);
    }
    console.log(`VS Code installed ${id} from ${vsix}`);
  } finally {
    fs.rmSync(profile, { recursive: true, force: true });
  }
}

main().catch((e: unknown) => {
  console.error(e);
  process.exit(1);
});
