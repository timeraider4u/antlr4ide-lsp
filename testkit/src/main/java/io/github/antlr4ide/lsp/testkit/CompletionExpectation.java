package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * What completion must offer at one caret marker. An entry of {@code foo.config.completion.json},
 * one per marker in the order of the markers:
 *
 * <pre>
 * [
 *   { "includes": ["y", "n", "m"], "excludes": ["yes"] },
 *   { "empty": true }
 * ]
 * </pre>
 *
 * @param includes labels that must be offered
 * @param excludes labels that must not be offered
 * @param empty whether nothing at all may be offered
 */
public record CompletionExpectation(List<String> includes, List<String> excludes, boolean empty) {

    public static List<CompletionExpectation> read(Path file) throws IOException {
        JsonElement root;
        try {
            root = JsonParser.parseString(Files.readString(file));
        } catch (JsonParseException e) {
            throw new IOException(file + ": not valid JSON: " + e.getMessage(), e);
        }
        if (!root.isJsonArray()) {
            throw new IOException(file + ": expected a JSON array with one entry per caret marker");
        }
        var result = new ArrayList<CompletionExpectation>();
        for (JsonElement element : (JsonArray) root) {
            if (!element.isJsonObject()) {
                throw new IOException(file + ": every entry must be an object");
            }
            JsonObject o = element.getAsJsonObject();
            for (String key : o.keySet()) {
                if (!List.of("includes", "excludes", "empty").contains(key)) {
                    throw new IOException(file + ": unknown key '" + key + "' in " + o);
                }
            }
            var expectation = new CompletionExpectation(strings(o, "includes"), strings(o, "excludes"),
                    o.has("empty") && o.get("empty").getAsBoolean());
            if (expectation.includes().isEmpty() && expectation.excludes().isEmpty() && !expectation.empty()) {
                throw new IOException(file + ": an entry needs includes, excludes or empty: " + o);
            }
            result.add(expectation);
        }
        return result;
    }

    private static List<String> strings(JsonObject o, String key) {
        if (!o.has(key)) {
            return List.of();
        }
        var list = new ArrayList<String>();
        o.getAsJsonArray(key).forEach(e -> list.add(e.getAsString()));
        return list;
    }

    /** A description of what is wrong with the offered labels, or null if they are fine. */
    String problem(List<String> offered) {
        if (empty && !offered.isEmpty()) {
            return "expected nothing, but got " + offered;
        }
        var missing = includes.stream().filter(l -> !offered.contains(l)).toList();
        var unwanted = excludes.stream().filter(offered::contains).toList();
        if (missing.isEmpty() && unwanted.isEmpty()) {
            return null;
        }
        var sb = new StringBuilder();
        if (!missing.isEmpty()) {
            sb.append("missing ").append(missing).append("; ");
        }
        if (!unwanted.isEmpty()) {
            sb.append("must not offer ").append(unwanted).append("; ");
        }
        return sb.append("offered ").append(offered).toString();
    }
}
