package io.github.antlr4ide.lsp.core;

/**
 * A syntax error as ANTLR reports it.
 *
 * @param line 1-based line
 * @param column 0-based column, counted in code points
 * @param length length of the offending token in code points, at least 1
 * @param message ANTLR's message
 */
public record SyntaxError(int line, int column, int length, String message) {}
