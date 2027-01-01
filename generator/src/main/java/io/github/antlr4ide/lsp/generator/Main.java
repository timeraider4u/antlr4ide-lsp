package io.github.antlr4ide.lsp.generator;

import java.io.PrintStream;
import java.io.UncheckedIOException;

/**
 * The generator's internal entry point, which the Gradle plug-in runs in a separate process: {@code
 * generate [options] <grammar.g4>...} and {@code client vscode [options]
 * <config.antlr4ide.json>...}. Its options may change between versions (decision 15).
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
    var request =
        new GenerateRequest(
            line.files(),
            line.packageName(),
            line.out(),
            line.examples(),
            line.ownSources(),
            line.settings());
    Generator.GenerateResult result = new Generator().generate(request);
    result.warnings().forEach(warning -> err.println("warning: " + warning));
    if (result.writtenConfig() != null) {
      out.println("wrote " + result.writtenConfig());
    }
    out.println("wrote " + result.baseClass());
    out.println("wrote " + result.highlighting());
    out.println("wrote " + result.navigation());
    result.packFiles().forEach(file -> out.println("wrote " + file));
    result.notes().forEach(note -> out.println("note: " + note));
  }

  private static void client(CommandLine line, PrintStream out) {
    var request =
        new ClientRequest(
            line.editor(),
            line.files(),
            line.out().toAbsolutePath(),
            line.overrides().toAbsolutePath(),
            line.name(),
            line.version());
    new Generator().client(request).forEach(out::println);
  }
}
