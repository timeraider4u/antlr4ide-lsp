package io.github.antlr4ide.lsp.core;

import java.util.List;

import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;

/** Turns syntax errors into the diagnostics an editor shows. */
public final class Diagnostics {

    public static final String SOURCE = "antlr4ide";

    private Diagnostics() {}

    public static List<Diagnostic> of(List<SyntaxError> errors, String text) {
        var lines = text.split("\r\n|\r|\n", -1);
        return errors.stream().map(e -> toDiagnostic(e, lines)).toList();
    }

    private static Diagnostic toDiagnostic(SyntaxError error, String[] lines) {
        int line = Math.max(0, error.line() - 1);
        String lineText = line < lines.length ? lines[line] : "";
        int start = utf16Column(lineText, error.column());
        int end = utf16Column(lineText, error.column() + error.length());
        if (end <= start) {
            end = start + 1;
        }
        var range = new Range(new Position(line, start), new Position(line, end));
        return new Diagnostic(range, error.message(), DiagnosticSeverity.Error, SOURCE);
    }

    /** ANTLR counts code points, the protocol counts UTF-16 units by default. */
    static int utf16Column(String lineText, int codePoints) {
        int units = 0;
        int seen = 0;
        while (seen < codePoints && units < lineText.length()) {
            units += Character.charCount(lineText.codePointAt(units));
            seen++;
        }
        return units + (codePoints - seen);
    }
}
