package io.github.antlr4ide.lsp.pack;

/** How a token is highlighted. The core maps these to the editor's standard token types. */
public enum Highlight {
    KEYWORD,
    NAME,
    STRING,
    NUMBER,
    COMMENT,
    OPERATOR,
}
