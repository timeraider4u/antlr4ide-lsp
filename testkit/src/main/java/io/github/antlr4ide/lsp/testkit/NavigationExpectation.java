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
 * Where go to definition and find references must lead from one caret marker. An entry of
 * {@code foo.g4.navigation.json}, one per marker in the order of the markers. Positions are
 * {@code "line:column"}, 1-based, of the start of each name:
 *
 * <pre>
 * [
 *   { "definition": ["12:1"], "references": ["3:9", "12:1", "20:5"] },
 *   { "definition": [] }
 * ]
 * </pre>
 *
 * <p>References include the definition itself. A key left out is not checked.
 *
 * @param definition where go to definition must lead, or null to skip the check
 * @param references every reference that must be found, or null to skip the check
 */
public record NavigationExpectation(List<String> definition, List<String> references) {

    public static List<NavigationExpectation> read(Path file) throws IOException {
        JsonElement root;
        try {
            root = JsonParser.parseString(Files.readString(file));
        } catch (JsonParseException e) {
            throw new IOException(file + ": not valid JSON: " + e.getMessage(), e);
        }
        if (!root.isJsonArray()) {
            throw new IOException(file + ": expected a JSON array with one entry per caret marker");
        }
        var result = new ArrayList<NavigationExpectation>();
        for (JsonElement element : (JsonArray) root) {
            if (!element.isJsonObject()) {
                throw new IOException(file + ": every entry must be an object");
            }
            JsonObject o = element.getAsJsonObject();
            for (String key : o.keySet()) {
                if (!List.of("definition", "references").contains(key)) {
                    throw new IOException(file + ": unknown key '" + key + "' in " + o);
                }
            }
            if (o.isEmpty()) {
                throw new IOException(file + ": an entry needs definition or references");
            }
            result.add(new NavigationExpectation(positions(o, "definition"), positions(o, "references")));
        }
        return result;
    }

    private static List<String> positions(JsonObject o, String key) throws IOException {
        if (!o.has(key)) {
            return null;
        }
        var list = new ArrayList<String>();
        for (JsonElement e : o.getAsJsonArray(key)) {
            String p = e.getAsString();
            if (!p.matches("\\d+:\\d+")) {
                throw new IOException("'" + p + "' is not line:column");
            }
            list.add(p);
        }
        return list.stream().sorted(NavigationExpectation::compare).toList();
    }

    static int compare(String a, String b) {
        String[] x = a.split(":");
        String[] y = b.split(":");
        int line = Integer.compare(Integer.parseInt(x[0]), Integer.parseInt(y[0]));
        return line != 0 ? line : Integer.compare(Integer.parseInt(x[1]), Integer.parseInt(y[1]));
    }
}
