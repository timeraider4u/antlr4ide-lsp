package io.github.antlr4ide.lsp.testkit;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * One entry of an expected-errors file such as {@code foo.config.errors.json}:
 *
 * <pre>
 * [
 *   { "line": 3, "column": 7, "message": "missing '='" },
 *   { "line": 9, "column": 1 }
 * ]
 * </pre>
 *
 * @param line 1-based line
 * @param column 1-based column
 * @param message a part of the expected message, or {@code null} to accept any message
 */
public record ExpectedError(int line, int column, String message) {

  /** The suffix that turns an example file name into its expected-errors file name. */
  public static final String SUFFIX = ".errors.json";

  public boolean matches(ReportedError actual) {
    return line == actual.line()
        && column == actual.column()
        && (message == null || actual.message().contains(message));
  }

  @Override
  public String toString() {
    return line + ":" + column + (message == null ? "" : " ..." + message + "...");
  }

  /** Errors as the text of an expected-errors file, one entry per line, with whole messages. */
  static String file(List<ReportedError> errors) {
    var gson = new GsonBuilder().disableHtmlEscaping().create();
    return errors.stream()
        .map(e -> {
          var entry = new JsonObject();
          entry.addProperty("line", e.line());
          entry.addProperty("column", e.column());
          entry.addProperty("message", e.message());
          return "  " + gson.toJson(entry);
        })
        .collect(Collectors.joining(",\n", "[\n", "\n]\n"));
  }

  public static List<ExpectedError> read(Path file) throws IOException {
    return JsonEntries.read(
        file,
        "entries of {line, column, message?}",
        Set.of("line", "column", "message"),
        o -> {
          if (!o.has("line") || !o.has("column")) {
            throw new IOException("every entry needs line and column");
          }
          String message = o.has("message") ? o.get("message").getAsString() : null;
          return new ExpectedError(o.get("line").getAsInt(), o.get("column").getAsInt(), message);
        });
  }
}
