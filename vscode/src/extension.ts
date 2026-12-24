// The extension for every pack in this repository. The shared client library finds Java, starts
// the server and adds the commands; this file only says which languages the server serves.
import type * as vscode from "vscode";
import * as client from "antlr4ide-lsp-vscode-client";

export function activate(context: vscode.ExtensionContext): Promise<client.ClientApi> {
  return client.activate(context, {
    prefix: "antlr4ide",
    name: "antlr4ide-lsp",
    languages: ["dotconfig", "antlr4", "kbuild", "cmdargs"],
  });
}

export function deactivate(): Promise<void> {
  return client.deactivate();
}
