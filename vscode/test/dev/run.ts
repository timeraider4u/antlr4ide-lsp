// Checks the development mode of ./gradlew runVsCode: starts VS Code with an extension folder that
// the Gradle plug-in wrote to build/antlr4ide/vscode-dev, and runs suite.ts inside it.
//   node dist/test/dev/run.js <build/antlr4ide/vscode-dev> <publisher.name>
// VSCODE_EXECUTABLE selects an installed VS Code; otherwise the latest stable is downloaded.
import * as fs from "node:fs";
import * as os from "node:os";
import * as path from "node:path";
import { runTests } from "@vscode/test-electron";

async function main(): Promise<void> {
  const [extension, id] = process.argv.slice(2);
  if (!extension || !id) {
    throw new Error("usage: run.js <extension folder> <publisher.name>");
  }
  const workspace = fs.mkdtempSync(path.join(os.tmpdir(), "antlr4ide-dev-"));
  try {
    await runTests({
      vscodeExecutablePath: process.env.VSCODE_EXECUTABLE || undefined,
      extensionDevelopmentPath: path.resolve(extension),
      extensionTestsPath: path.join(__dirname, "suite.js"),
      extensionTestsEnv: { ANTLR4IDE_DEV_EXTENSION: path.resolve(extension), ANTLR4IDE_DEV_ID: id },
      launchArgs: [workspace, "--disable-extensions", "--disable-gpu"],
    });
  } finally {
    fs.rmSync(workspace, { recursive: true, force: true });
  }
}

main().catch((e: unknown) => {
  console.error(e);
  process.exit(1);
});
