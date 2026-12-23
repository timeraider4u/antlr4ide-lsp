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
        var positions = new TextPositions(text);
        return errors.stream().map(e -> toDiagnostic(e, positions)).toList();
    }

    private static Diagnostic toDiagnostic(SyntaxError error, TextPositions positions) {
        Position start = positions.position(error.line(), error.column());
        Position end = positions.position(error.line(), error.column() + error.length());
        if (end.getCharacter() <= start.getCharacter()) {
            end = new Position(start.getLine(), start.getCharacter() + 1);
        }
        return new Diagnostic(new Range(start, end), error.message(), DiagnosticSeverity.Error, SOURCE);
    }
}
