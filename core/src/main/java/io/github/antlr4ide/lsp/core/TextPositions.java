package io.github.antlr4ide.lsp.core;

import java.util.ArrayList;

import org.antlr.v4.runtime.Token;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;

/**
 * Converts between ANTLR positions (1-based lines, columns and indexes in code points) and
 * protocol positions (0-based lines, columns in UTF-16 units).
 */
public final class TextPositions {

    private final String text;
    /** UTF-16 offset of the start of each line. */
    private final int[] lineStarts;

    public TextPositions(String text) {
        this.text = text;
        var starts = new ArrayList<Integer>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || (c == '\r' && (i + 1 >= text.length() || text.charAt(i + 1) != '\n'))) {
                starts.add(i + 1);
            }
        }
        this.lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
    }

    public int lineCount() {
        return lineStarts.length;
    }

    /** The text of a 0-based line, without its line break. */
    public String line(int line) {
        if (line < 0 || line >= lineStarts.length) {
            return "";
        }
        int start = lineStarts[line];
        int end = line + 1 < lineStarts.length ? lineStarts[line + 1] : text.length();
        while (end > start && (text.charAt(end - 1) == '\n' || text.charAt(end - 1) == '\r')) {
            end--;
        }
        return text.substring(start, end);
    }

    /** A position from ANTLR's 1-based line and 0-based column in code points. */
    public Position position(int antlrLine, int codePointColumn) {
        int line = Math.max(0, antlrLine - 1);
        return new Position(line, utf16Column(line(line), codePointColumn));
    }

    public Position start(Token token) {
        return position(token.getLine(), token.getCharPositionInLine());
    }

    /** The position just after a token, which may span lines. */
    public Position end(Token token) {
        return within(token, token.getText().length());
    }

    /** The position {@code utf16Offset} units into a token's text. */
    public Position within(Token token, int utf16Offset) {
        Position start = start(token);
        String part = token.getText().substring(0, Math.min(utf16Offset, token.getText().length()));
        int lastBreak = Math.max(part.lastIndexOf('\n'), part.lastIndexOf('\r'));
        if (lastBreak < 0) {
            return new Position(start.getLine(), start.getCharacter() + part.length());
        }
        int breaks = (int) part.chars().filter(c -> c == '\n').count();
        breaks += (int) countLoneCarriageReturns(part);
        return new Position(start.getLine() + breaks, part.length() - lastBreak - 1);
    }

    public Range range(Token token) {
        return new Range(start(token), end(token));
    }

    /** The UTF-16 offset in the whole text of a protocol position, clamped to the text. */
    public int offset(Position position) {
        int line = Math.clamp(position.getLine(), 0, lineStarts.length - 1);
        int lineLength = line(line).length();
        return lineStarts[line] + Math.clamp(position.getCharacter(), 0, lineLength);
    }

    /** The code point index, as ANTLR's token start and stop indexes count, of a protocol position. */
    public int codePointIndex(Position position) {
        return text.codePointCount(0, offset(position));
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

    private static long countLoneCarriageReturns(String s) {
        long count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\r' && (i + 1 >= s.length() || s.charAt(i + 1) != '\n')) {
                count++;
            }
        }
        return count;
    }

}
