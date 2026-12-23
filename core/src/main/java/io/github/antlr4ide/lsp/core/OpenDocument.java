package io.github.antlr4ide.lsp.core;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/**
 * An open document that a pack handles, with what is known about its current text. The text is
 * parsed once, when first needed, and the parse tree and symbols are shared by all requests until
 * the next change replaces this object.
 */
final class OpenDocument {

  private final String uri;
  private final String text;
  private final LanguagePack pack;
  private ParseResult parsed;
  private Symbols symbols;

  OpenDocument(String uri, String text, LanguagePack pack) {
    this.uri = uri;
    this.text = text;
    this.pack = pack;
  }

  String uri() {
    return uri;
  }

  String text() {
    return text;
  }

  LanguagePack pack() {
    return pack;
  }

  synchronized ParseResult parsed() {
    if (parsed == null) {
      parsed = DocumentParser.parse(pack, text);
    }
    return parsed;
  }

  synchronized Symbols symbols() {
    if (symbols == null) {
      symbols = Symbols.of(pack, parsed(), text);
    }
    return symbols;
  }
}
