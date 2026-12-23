package io.github.antlr4ide.lsp.testkit;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.lsp4j.Position;

/**
 * An example with caret markers: the text without them, and where each one stood.
 *
 * @param text the text with every marker removed
 * @param carets the marker positions in that text, in order
 */
record CaretMarkers(String text, List<Position> carets) {

    static CaretMarkers parse(String marked, String marker) {
        var text = new StringBuilder();
        var carets = new ArrayList<Position>();
        int line = 0;
        int column = 0;
        int i = 0;
        while (i < marked.length()) {
            if (marked.startsWith(marker, i)) {
                carets.add(new Position(line, column));
                i += marker.length();
                continue;
            }
            char c = marked.charAt(i);
            text.append(c);
            if (c == '\n' || (c == '\r' && (i + 1 >= marked.length() || marked.charAt(i + 1) != '\n'))) {
                line++;
                column = 0;
            } else if (c != '\r') {
                column++;
            }
            i++;
        }
        return new CaretMarkers(text.toString(), carets);
    }
}
