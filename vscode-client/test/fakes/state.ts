// What the fake vscode and vscode-languageclient modules record, and how they behave: the unit
// tests of index.ts read and set it. esbuild swaps the fakes in for the real modules (npm test).

export interface FakeClient {
  id: string;
  name: string;
  serverOptions: { command: string; args: string[] };
  clientOptions: { documentSelector: { language: string }[] };
  running: boolean;
  stopped: boolean;
}

export const state = {
  /** The java.home setting per prefix. */
  settings: new Map<string, string>(),
  commands: new Map<string, (...args: unknown[]) => unknown>(),
  configurationListeners: [] as ((e: { affectsConfiguration(section: string): boolean }) => void)[],
  executed: [] as unknown[][],
  /** Messages shown, and the button the user "clicks" on the next one. */
  errorMessages: [] as string[],
  infoMessages: [] as string[],
  nextChoice: undefined as string | undefined,
  log: [] as string[],
  shown: 0,
  clients: [] as FakeClient[],
  /** Whether the next client's start fails. */
  startFails: false,
};

export function reset(): void {
  state.settings.clear();
  state.commands.clear();
  state.configurationListeners.length = 0;
  state.executed.length = 0;
  state.errorMessages.length = 0;
  state.infoMessages.length = 0;
  state.nextChoice = undefined;
  state.log.length = 0;
  state.shown = 0;
  state.clients.length = 0;
  state.startFails = false;
}

/** Waits until work that was not awaited, such as a restart or a notification's button, is done. */
export async function until(what: string, done: () => boolean, timeoutMs = 5_000): Promise<void> {
  const end = Date.now() + timeoutMs;
  while (!done()) {
    if (Date.now() > end) {
      throw new Error(`Timed out waiting for ${what}`);
    }
    await new Promise((resolve) => setTimeout(resolve, 10));
  }
}
