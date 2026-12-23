package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.core.Completion;
import io.github.antlr4ide.lsp.core.DocumentParser;
import io.github.antlr4ide.lsp.core.Highlighting;
import io.github.antlr4ide.lsp.core.Navigation;
import io.github.antlr4ide.lsp.core.Outline;
import io.github.antlr4ide.lsp.core.Symbols;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.nio.file.Path;
import java.util.List;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.Position;

/**
 * The core functions, without the protocol: fast, and the first place to look when a test fails.
 */
record DirectLevel(LanguagePack pack) implements Level {

  @Override
  public List<ReportedError> errors(Path path, String text) {
    return DocumentParser.parse(pack, text).errors().stream()
        .map(e -> new ReportedError(e.line(), e.column() + 1, e.message()))
        .sorted(Level.BY_POSITION)
        .toList();
  }

  @Override
  public List<String> highlight(Path path, String text) {
    return Expectations.highlight(Highlighting.of(pack, text), Highlighting.LEGEND, text);
  }

  @Override
  public List<String> outline(Path path, String text) {
    return Expectations.outline(Outline.of(pack, DocumentParser.parse(pack, text), text));
  }

  @Override
  public List<String> completion(Path path, String text, Position caret) {
    return Completion.at(pack, text, caret).stream()
        .map(CompletionItem::getLabel)
        .sorted()
        .toList();
  }

  private Symbols symbols(String text) {
    return Symbols.of(pack, DocumentParser.parse(pack, text), text);
  }

  @Override
  public List<String> definition(Path path, String text, Position caret) {
    return Level.starts(Navigation.definition(symbols(text), path.toUri().toString(), caret));
  }

  @Override
  public List<String> references(Path path, String text, Position caret) {
    return Level.starts(Navigation.references(symbols(text), path.toUri().toString(), caret, true));
  }
}
