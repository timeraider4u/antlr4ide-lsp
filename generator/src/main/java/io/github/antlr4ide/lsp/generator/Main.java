package io.github.antlr4ide.lsp.generator;

import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/**
 * The command line: {@code antlr4ide-lsp-generator generate|scaffold [options] <grammar.g4>...} and
 * {@code antlr4ide-lsp-generator client vscode [options] <config.antlr4ide.json>...}.
 */
public final class Main {

  /** Exit status when the grammars or the config file are wrong. */
  static final int FAILED = 1;

  /** Exit status when the command line is wrong. */
  static final int USAGE = 2;

  private Main() {}

  public static void main(String[] args) {
    int status = run(args, System.out, System.err);
    if (status != 0) {
      System.exit(status);
    }
  }

  /** Runs the generator; returns the exit status. */
  static int run(String[] args, PrintStream out, PrintStream err) {
    CommandLine line;
    try {
      line = CommandLine.parse(args);
    } catch (IllegalArgumentException e) {
      err.println("error: " + e.getMessage());
      err.println();
      err.print(CommandLine.USAGE);
      return USAGE;
    }
    try {
      switch (line.command()) {
        case "generate" -> generate(line, out, err);
        case "scaffold" -> scaffold(line, out);
        default -> client(line, out);
      }
      return 0;
    } catch (GeneratorException e) {
      e.problems().forEach(problem -> err.println("error: " + problem));
      return FAILED;
    } catch (UncheckedIOException e) {
      err.println("error: " + e.getCause().getMessage());
      return FAILED;
    }
  }

  private static void generate(CommandLine line, PrintStream out, PrintStream err) {
    var generator = new Generator();
    var request =
        new GenerateRequest(
            line.files(),
            line.config(),
            line.packageName(),
            line.out(),
            line.guessesDir(),
            line.has("--write-config"),
            line.packFiles());
    Generator.GenerateResult result = generator.generate(request);
    result.warnings().forEach(warning -> err.println("warning: " + warning));
    if (result.writtenConfig() != null) {
      out.println("wrote " + result.writtenConfig());
    }
    out.println("wrote " + result.baseClass());
    out.println("wrote " + result.resolvedConfig());
    out.println("wrote " + result.guesses());
    result.packFiles().forEach(file -> out.println("wrote " + file));
    result.notes().forEach(note -> out.println("note: " + note));
    if (line.has("--explain")) {
      out.println();
      out.print(generator.explain(line.files(), line.config()));
    }
  }

  private static void scaffold(CommandLine line, PrintStream out) {
    Path dir = line.dir() != null ? line.dir() : Path.of("");
    var request =
        new ScaffoldRequest(
            line.files(),
            dir.toAbsolutePath(),
            line.packageName(),
            line.libs(),
            line.has("--bundle"),
            line.has("--force"),
            line.clients(),
            !line.has("--no-build-file"));
    Generator.ScaffoldResult result = new Generator().scaffold(request);
    result.report().forEach(out::println);
    out.println();
    out.print(result.suggestions());
  }

  private static void client(CommandLine line, PrintStream out) {
    Path dir = line.dir() != null ? line.dir() : Path.of("");
    var request =
        new ClientRequest(
            line.editor(),
            line.files(),
            dir.toAbsolutePath(),
            line.name(),
            line.prefix(),
            line.has("--force"));
    new Generator().client(request).forEach(out::println);
  }
}
