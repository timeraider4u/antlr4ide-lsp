package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensLegend;
import org.eclipse.lsp4j.SymbolKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExpectationsTest {

    @TempDir
    Path dir;

    @Test
    void caretMarkersAreRemovedAndTheirPositionsKept() {
        var marked = CaretMarkers.parse("a‸b ‸\r\nc‸\n‸", "‸");
        assertEquals("ab \r\nc\n", marked.text());
        assertEquals(List.of(new Position(0, 1), new Position(0, 3), new Position(1, 1), new Position(2, 0)),
                marked.carets());
    }

    @Test
    void longerMarkersWork() {
        var marked = CaretMarkers.parse("x<|>y", "<|>");
        assertEquals("xy", marked.text());
        assertEquals(List.of(new Position(0, 1)), marked.carets());
    }

    @Test
    void highlightLinesDecodeRelativePositions() {
        var legend = new SemanticTokensLegend(List.of("keyword", "string"), List.of());
        var tokens = new SemanticTokens(List.of(0, 0, 2, 0, 0, 0, 3, 5, 1, 0, 1, 1, 3, 0, 0));
        assertEquals(List.of("1:1 keyword if", "1:4 string \"a\\tb\"", "2:2 keyword for"),
                Expectations.highlight(tokens, legend, "if \"a\tb\"\n for"));
    }

    @Test
    void outlineLinesAreIndentedByLevel() {
        var child = new DocumentSymbol("inner", SymbolKind.Field, range(1, 2), range(1, 4));
        var parent = new DocumentSymbol("outer", SymbolKind.Class, range(0, 0), range(0, 6));
        parent.setChildren(List.of(child));
        assertEquals(List.of("outer class 1:7", "  inner field 2:5"), Expectations.outline(List.of(parent)));
    }

    private static Range range(int line, int character) {
        return new Range(new Position(line, character), new Position(line, character + 1));
    }

    @Test
    void completionExpectationsReportWhatIsWrong() throws IOException {
        Path file = dir.resolve("x.completion.json");
        Files.writeString(file, """
                [ { "includes": ["y", "n"], "excludes": ["yes"] }, { "empty": true } ]
                """);
        var expected = CompletionExpectation.read(file);
        assertNull(expected.get(0).problem(List.of("m", "n", "y")));
        assertTrue(expected.get(0).problem(List.of("n")).contains("missing [y]"));
        assertTrue(expected.get(0).problem(List.of("n", "y", "yes")).contains("must not offer [yes]"));
        assertNull(expected.get(1).problem(List.of()));
        assertTrue(expected.get(1).problem(List.of("y")).contains("expected nothing"));
    }

    @Test
    void brokenCompletionFilesAreReported() throws IOException {
        Path file = dir.resolve("x.completion.json");
        Files.writeString(file, "[ { } ]");
        assertThrows(IOException.class, () -> CompletionExpectation.read(file));
        Files.writeString(file, "[ { \"include\": [\"y\"] } ]");
        assertThrows(IOException.class, () -> CompletionExpectation.read(file));
        Files.writeString(file, "{ }");
        assertThrows(IOException.class, () -> CompletionExpectation.read(file));
    }
}
