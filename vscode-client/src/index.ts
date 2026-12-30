// The shared VS Code client of antlr4ide-lsp language servers (decision 13): every extension the
// generator scaffolds, ours included, is a few lines on top of this. It finds Java, starts the
// server jars in the extension's server/ folder, and adds a restart and an output command. In the
// development mode of ./gradlew runVsCode (dev.ts) it starts the build's server jar instead.
import * as path from "node:path";
import * as vscode from "vscode";
import { LanguageClient, type LanguageClientOptions, type ServerOptions } from "vscode-languageclient/node";
import { copyJar, devServerJar, removeCopy, watchFile } from "./dev";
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
  /**
   * In the development mode: whether a build has changed package.json since activation, so the
   * window runs an older package.json until it reloads. Always false outside it.
   */
  packageJsonChanged(): boolean;
}

let client: LanguageClient | undefined;
let output: vscode.LogOutputChannel;
/** In the development mode: the build's server jar, and the copy the running server uses. */
let devJar: string | undefined;
let copy: string | undefined;
let packageJsonChanged = false;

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
  devJar = devServerJar(context.extensionPath);
  packageJsonChanged = false;
  if (devJar) {
    const jar = devJar;
    output.info(`Development mode: the server is ${jar}`);
    context.subscriptions.push(
      watchFile(jar, () => {
        output.info(`The build replaced ${jar}: restarting the server`);
        void restart(context, options);
      }),
      watchFile(context.asAbsolutePath("package.json"), () => {
        packageJsonChanged = true;
        output.info("The build changed package.json: offering a reload");
        void offerReload(options);
      }),
    );
  }
  await start(context, options);
  return {
    serverInfo: () => (client?.isRunning() ? client.initializeResult?.serverInfo : undefined),
    packageJsonChanged: () => packageJsonChanged,
  };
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

  const classpath = serverClasspath(context, options);
  if (classpath === undefined) {
    return;
  }
  const serverOptions: ServerOptions = { command: java.executable, args: ["-cp", classpath, MAIN_CLASS] };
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

/** The jars in server/, or in the development mode a fresh copy of the build's server jar. */
function serverClasspath(context: vscode.ExtensionContext, options: ClientOptions): string | undefined {
  if (!devJar) {
    return path.join(context.asAbsolutePath("server"), "*");
  }
  try {
    copy = copyJar(devJar, options.prefix);
    return copy;
  } catch (e) {
    output.error(`Cannot copy the server jar: ${String(e)}`);
    void vscode.window.showErrorMessage(
      `${options.name}: there is no server jar ${devJar}. The server starts once a build writes it.`,
    );
    return undefined;
  }
}

async function stop(): Promise<void> {
  const c = client;
  client = undefined;
  if (c) {
    await c.stop();
  }
  if (copy) {
    removeCopy(copy);
    copy = undefined;
  }
}

/** The development mode: a build changed package.json, which VS Code reads only on a reload. */
async function offerReload(options: ClientOptions): Promise<void> {
  const choice = await vscode.window.showInformationMessage(
    `${options.name}: the build changed package.json. Reload the window to use it.`,
    "Reload Window",
  );
  if (choice === "Reload Window") {
    await vscode.commands.executeCommand("workbench.action.reloadWindow");
  }
}

async function restart(context: vscode.ExtensionContext, options: ClientOptions): Promise<void> {
  await stop();
  await start(context, options);
}
