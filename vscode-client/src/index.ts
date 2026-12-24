// The shared VS Code client of antlr4ide-lsp language servers (decision 13): every extension the
// generator scaffolds, ours included, is a few lines on top of this. It finds Java, starts the
// server jars in the extension's server/ folder, and adds a restart and an output command.
import * as path from "node:path";
import * as vscode from "vscode";
import { LanguageClient, type LanguageClientOptions, type ServerOptions } from "vscode-languageclient/node";
import { findJava, JavaNotFoundError } from "./java";

export { findJava, JavaNotFoundError, parseJavaVersion, REQUIRED_JAVA } from "./java";
export type { JavaRuntime, JavaSearch } from "./java";

const MAIN_CLASS = "io.github.antlr4ide.lsp.core.ServerLauncher";

export interface ClientOptions {
  /**
   * Prefix of the extension's commands and settings, as contributed in its package.json:
   * <prefix>.restartServer, <prefix>.showOutput, <prefix>.java.home and <prefix>.trace.server.
   * Two extensions need different prefixes.
   */
  prefix: string;
  /** Name of the output channel and of the client in messages. */
  name: string;
  /** Ids of the languages the server handles, as contributed in package.json. */
  languages: string[];
}

/** What activate returns to other extensions and to end-to-end tests. */
export interface ClientApi {
  /** Name and version of the connected server, or undefined if it is not running. */
  serverInfo(): { name: string; version?: string } | undefined;
}

let client: LanguageClient | undefined;
let output: vscode.LogOutputChannel;

/** Starts the server; call it from the extension's activate. */
export async function activate(context: vscode.ExtensionContext, options: ClientOptions): Promise<ClientApi> {
  output = vscode.window.createOutputChannel(options.name, { log: true });
  context.subscriptions.push(
    output,
    vscode.commands.registerCommand(`${options.prefix}.restartServer`, () => restart(context, options)),
    vscode.commands.registerCommand(`${options.prefix}.showOutput`, () => output.show()),
    vscode.workspace.onDidChangeConfiguration((e) => {
      if (e.affectsConfiguration(`${options.prefix}.java.home`)) {
        void restart(context, options);
      }
    }),
  );
  await start(context, options);
  return { serverInfo: () => (client?.isRunning() ? client.initializeResult?.serverInfo : undefined) };
}

/** Stops the server; call it from the extension's deactivate. */
export async function deactivate(): Promise<void> {
  await stop();
}

async function start(context: vscode.ExtensionContext, options: ClientOptions): Promise<void> {
  const settingName = `${options.prefix}.java.home`;
  let java;
  try {
    java = await findJava({
      settingName,
      setting: vscode.workspace.getConfiguration(options.prefix).get<string>("java.home"),
      env: process.env,
      platform: process.platform,
    });
  } catch (e) {
    const message = e instanceof JavaNotFoundError ? e.message : `Cannot start Java: ${String(e)}`;
    output.error(message);
    // Not awaited: activation must not wait until someone clicks the notification.
    void vscode.window.showErrorMessage(`${options.name}: ${message}`, "Open Settings").then((choice) => {
      if (choice === "Open Settings") {
        void vscode.commands.executeCommand("workbench.action.openSettings", settingName);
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
    documentSelector: options.languages.map((language) => ({ language })),
    outputChannel: output,
  };

  // The client id is the prefix, so the setting <prefix>.trace.server logs the messages.
  client = new LanguageClient(options.prefix, options.name, serverOptions, clientOptions);
  try {
    await client.start();
    const info = client.initializeResult?.serverInfo;
    output.info(`Connected to ${info?.name ?? "server"} ${info?.version ?? ""}`.trim());
  } catch (e) {
    output.error(`The language server failed to start: ${String(e)}`);
    void vscode.window.showErrorMessage(
      `${options.name}: the language server failed to start. See the output for details.`,
    );
  }
}

async function stop(): Promise<void> {
  const c = client;
  client = undefined;
  if (c) {
    await c.stop();
  }
}

async function restart(context: vscode.ExtensionContext, options: ClientOptions): Promise<void> {
  await stop();
  await start(context, options);
}
