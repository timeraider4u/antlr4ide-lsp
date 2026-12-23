package io.github.antlr4ide.lsp.pack;

/** How a token is highlighted. The core maps these to the editor's standard token types. */
public enum Highlight {
    KEYWORD,
    NAME,
    STRING,
    NUMBER,
    COMMENT,
    OPERATOR,
    /** Something called, such as a parser rule in a grammar. */
    FUNCTION,
    /** A type, such as a token in a grammar. */
    TYPE,
}
