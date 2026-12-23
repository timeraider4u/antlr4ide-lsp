import * as path from "node:path";
import * as vscode from "vscode";
import {
  LanguageClient,
  type LanguageClientOptions,
  type ServerOptions,
} from "vscode-languageclient/node";
import { findJava, JavaNotFoundError } from "./java";

const CLIENT_ID = "antlr4ide";
const CLIENT_NAME = "antlr4ide-lsp";
const MAIN_CLASS = "io.github.antlr4ide.lsp.core.ServerLauncher";

// The files the server handles. Empty in phase 0: no language pack exists yet, so the client
// only connects. Phase 1 adds kernel .config files.
const DOCUMENT_SELECTOR: LanguageClientOptions["documentSelector"] = [];

let client: LanguageClient | undefined;
let output: vscode.LogOutputChannel;

/** What activate returns to other extensions and to the end-to-end test. */
export interface Antlr4ideApi {
  /** Name and version of the connected server, or undefined if it is not running. */
  serverInfo(): { name: string; version?: string } | undefined;
}

export async function activate(context: vscode.ExtensionContext): Promise<Antlr4ideApi> {
  output = vscode.window.createOutputChannel(CLIENT_NAME, { log: true });
  context.subscriptions.push(
    output,
    vscode.commands.registerCommand("antlr4ide.restartServer", () => restart(context)),
    vscode.commands.registerCommand("antlr4ide.showOutput", () => output.show()),
    vscode.workspace.onDidChangeConfiguration((e) => {
      if (e.affectsConfiguration("antlr4ide.java.home")) {
        void restart(context);
      }
    }),
  );
  await start(context);
  return { serverInfo: () => (client?.isRunning() ? client.initializeResult?.serverInfo : undefined) };
}

export async function deactivate(): Promise<void> {
  await stop();
}

async function start(context: vscode.ExtensionContext): Promise<void> {
  let java;
  try {
    java = await findJava({
      setting: vscode.workspace.getConfiguration("antlr4ide").get<string>("java.home"),
      env: process.env,
      platform: process.platform,
    });
  } catch (e) {
    const message = e instanceof JavaNotFoundError ? e.message : `Cannot start Java: ${String(e)}`;
    output.error(message);
    // Not awaited: activation must not wait until someone clicks the notification.
    void vscode.window.showErrorMessage(`${CLIENT_NAME}: ${message}`, "Open Settings").then((choice) => {
      if (choice === "Open Settings") {
        void vscode.commands.executeCommand("workbench.action.openSettings", "antlr4ide.java.home");
      }
    });
    return;
  }
  output.info(`Using Java ${java.version} from ${java.source}: ${java.executable}`);

  const serverDir = context.asAbsolutePath("server");
  const serverOptions: ServerOptions = {
    command: java.executable,
    args: ["-cp", path.join(serverDir, "*"), MAIN_CLASS],
  };
  const clientOptions: LanguageClientOptions = {
    documentSelector: DOCUMENT_SELECTOR,
    outputChannel: output,
  };

  client = new LanguageClient(CLIENT_ID, CLIENT_NAME, serverOptions, clientOptions);
  try {
    await client.start();
    const info = client.initializeResult?.serverInfo;
    output.info(`Connected to ${info?.name ?? "server"} ${info?.version ?? ""}`.trim());
  } catch (e) {
    output.error(`The language server failed to start: ${String(e)}`);
    void vscode.window.showErrorMessage(`${CLIENT_NAME}: the language server failed to start. See the output for details.`);
  }
}

async function stop(): Promise<void> {
  const c = client;
  client = undefined;
  if (c) {
    await c.stop();
  }
}

async function restart(context: vscode.ExtensionContext): Promise<void> {
  await stop();
  await start(context);
}
