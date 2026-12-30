// The generic extension that the Gradle plug-in io.github.antlr4ide.lsp puts into every extension it
// builds (decision 24). It is bundled once, with this library, into one extension.js; everything
// that differs between extensions comes from the extension's own package.json at run time.
import type * as vscode from "vscode";
import * as client from "./index";

/**
 * The client options from an extension's package.json: the prefix and name from its "antlr4ide"
 * field, and the ids of the languages it contributes.
 */
export function optionsFrom(packageJson: unknown): client.ClientOptions {
  const pkg = (packageJson ?? {}) as {
    antlr4ide?: { prefix?: unknown; name?: unknown };
    contributes?: { languages?: { id?: unknown }[] };
  };
  const prefix = pkg.antlr4ide?.prefix;
  if (typeof prefix !== "string" || prefix === "") {
    throw new Error('package.json has no "antlr4ide": { "prefix": ... }');
  }
  const name = typeof pkg.antlr4ide?.name === "string" ? pkg.antlr4ide.name : prefix;
  const languages = (pkg.contributes?.languages ?? [])
    .map((language) => language.id)
    .filter((id): id is string => typeof id === "string");
  return { prefix, name, languages };
}

export function activate(context: vscode.ExtensionContext): Promise<client.ClientApi> {
  return client.activate(context, optionsFrom(context.extension.packageJSON));
}

export function deactivate(): Promise<void> {
  return client.deactivate();
}
