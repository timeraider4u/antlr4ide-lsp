// Starts VS Code with this extension and runs suite.ts inside it.
// VSCODE_EXECUTABLE selects an installed VS Code; otherwise the latest stable is downloaded.
import * as path from "node:path";
import { runTests } from "@vscode/test-electron";

async function main(): Promise<void> {
  const root = path.resolve(__dirname, "../../..");
  try {
    await runTests({
      vscodeExecutablePath: process.env.VSCODE_EXECUTABLE || undefined,
      extensionDevelopmentPath: root,
      extensionTestsPath: path.join(root, "dist/test/e2e/suite.js"),
      launchArgs: [path.join(root, "test/e2e/workspace"), "--disable-extensions", "--disable-gpu"],
    });
  } catch {
    console.error("End-to-end test failed");
    process.exit(1);
  }
}

void main();
