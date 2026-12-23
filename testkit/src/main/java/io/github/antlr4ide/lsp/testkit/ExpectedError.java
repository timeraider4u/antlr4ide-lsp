package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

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
        return line == actual.line() && column == actual.column()
                && (message == null || actual.message().contains(message));
    }

    @Override
    public String toString() {
        return line + ":" + column + (message == null ? "" : " ..." + message + "...");
    }

    public static List<ExpectedError> read(Path file) throws IOException {
        JsonElement root;
        try {
            root = JsonParser.parseString(Files.readString(file));
        } catch (JsonParseException e) {
            throw new IOException(file + ": not valid JSON: " + e.getMessage(), e);
        }
        if (!root.isJsonArray()) {
            throw new IOException(file + ": expected a JSON array of {line, column, message?}");
        }
        var result = new ArrayList<ExpectedError>();
        for (JsonElement element : (JsonArray) root) {
            if (!element.isJsonObject()) {
                throw new IOException(file + ": every entry must be an object");
            }
            var o = element.getAsJsonObject();
            if (!o.has("line") || !o.has("column")) {
                throw new IOException(file + ": every entry needs line and column: " + o);
            }
            String message = o.has("message") ? o.get("message").getAsString() : null;
            result.add(new ExpectedError(o.get("line").getAsInt(), o.get("column").getAsInt(), message));
        }
        return result;
    }
}
