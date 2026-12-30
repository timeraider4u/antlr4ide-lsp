// A fake of the parts of the vscode API that index.ts uses.
import { state } from "./state";

const disposable = { dispose(): void {} };

export const window = {
  createOutputChannel(name: string) {
    return {
      name,
      info: (message: string) => state.log.push(`info: ${message}`),
      error: (message: string) => state.log.push(`error: ${message}`),
      show: () => state.shown++,
      dispose(): void {},
    };
  },
  showErrorMessage(message: string): Promise<string | undefined> {
    state.errorMessages.push(message);
    return Promise.resolve(state.nextChoice);
  },
  showInformationMessage(message: string): Promise<string | undefined> {
    state.infoMessages.push(message);
    return Promise.resolve(state.nextChoice);
  },
};

export const commands = {
  registerCommand(command: string, callback: (...args: unknown[]) => unknown) {
    state.commands.set(command, callback);
    return disposable;
  },
  executeCommand(...args: unknown[]): Promise<void> {
    state.executed.push(args);
    return Promise.resolve();
  },
};

export const workspace = {
  getConfiguration(section: string) {
    return { get: (key: string) => (key === "java.home" ? state.settings.get(section) : undefined) };
  },
  onDidChangeConfiguration(listener: (typeof state.configurationListeners)[number]) {
    state.configurationListeners.push(listener);
    return disposable;
  },
};
