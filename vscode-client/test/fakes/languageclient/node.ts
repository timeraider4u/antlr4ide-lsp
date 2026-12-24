// A fake of vscode-languageclient/node: a client that records how it was made and started.
import { type FakeClient, state } from "../state";

export class LanguageClient {
  private readonly fake: FakeClient;
  initializeResult: { serverInfo: { name: string; version?: string } } | undefined;

  constructor(
    id: string,
    name: string,
    serverOptions: FakeClient["serverOptions"],
    clientOptions: FakeClient["clientOptions"],
  ) {
    this.fake = { id, name, serverOptions, clientOptions, running: false, stopped: false };
    state.clients.push(this.fake);
  }

  start(): Promise<void> {
    if (state.startFails) {
      return Promise.reject(new Error("exit code 1"));
    }
    this.fake.running = true;
    this.initializeResult = { serverInfo: { name: "antlr4ide-lsp", version: "1.2.3" } };
    return Promise.resolve();
  }

  isRunning(): boolean {
    return this.fake.running;
  }

  stop(): Promise<void> {
    this.fake.running = false;
    this.fake.stopped = true;
    return Promise.resolve();
  }
}
