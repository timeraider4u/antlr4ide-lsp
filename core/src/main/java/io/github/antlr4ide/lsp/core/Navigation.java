package io.github.antlr4ide.lsp.core;

import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.Token;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightKind;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.WorkspaceEdit;

/**
 * Go to definition, find references, occurrence highlighting and rename, within one document. Names
 * match by their text and, where a {@link io.github.antlr4ide.lsp.pack.Reference} says so, by the
 * kind of definition.
 */
public final class Navigation {

  private Navigation() {}

  public static List<Location> definition(Symbols symbols, String uri, Position position) {
    return symbols
        .at(position)
        .map(o -> symbols.definitionsOf(o).stream().map(d -> new Location(uri, d.range())).toList())
        .orElse(List.of());
  }

  public static List<Location> references(
      Symbols symbols, String uri, Position position, boolean includeDeclaration) {
    return symbols
        .at(position)
        .map(o ->
            symbols.related(o).stream()
                .filter(n -> includeDeclaration || !n.isDefinition())
                .map(n -> new Location(uri, n.range()))
                .toList())
        .orElse(List.of());
  }

  public static List<DocumentHighlight> highlights(Symbols symbols, Position position) {
    return symbols
        .at(position)
        .map(o ->
            symbols.related(o).stream()
                .map(n ->
                    new DocumentHighlight(
                        n.range(),
                        n.isDefinition()
                            ? DocumentHighlightKind.Write
                            : DocumentHighlightKind.Read))
                .toList())
        .orElse(List.of());
  }

  /** The name a rename would change, or empty if there is none at the position. */
  public static Optional<PrepareRenameResult> prepareRename(Symbols symbols, Position position) {
    return symbols.at(position).map(o -> new PrepareRenameResult(o.range(), o.name()));
  }

  /**
   * Renames every occurrence of the name at the position. The new name must be a single token of
   * the same type as the old one, so the grammar still reads it the same way: in a grammar,
   * renaming rule {@code expr} to {@code Expr} would turn it into a lexer rule.
   *
   * @throws IllegalArgumentException if the new name is not such a token
   */
  public static Optional<WorkspaceEdit> rename(
      LanguagePack pack, Symbols symbols, String uri, Position position, String newName) {
    Optional<Symbols.Occurrence> at = symbols.at(position);
    if (at.isEmpty()) {
      return Optional.empty();
    }
    Symbols.Occurrence occurrence = at.get();
    int type = occurrence.token().getType();
    if (!isSingleToken(pack, newName, type)) {
      throw new IllegalArgumentException(
          "'"
              + newName
              + "' is not a valid name here: it must read as the "
              + "same kind of token as '"
              + occurrence.name()
              + "'");
    }
    var edits = new ArrayList<TextEdit>();
    for (Symbols.Occurrence o : symbols.related(occurrence)) {
      edits.add(new TextEdit(o.range(), newName));
    }
    return Optional.of(new WorkspaceEdit(Map.of(uri, edits)));
  }

  static boolean isSingleToken(LanguagePack pack, String text, int type) {
    var lexer = pack.createLexer(CharStreams.fromString(text));
    lexer.removeErrorListeners();
    var errors = new int[1];
    lexer.addErrorListener(
        new org.antlr.v4.runtime.BaseErrorListener() {
          @Override
          public void syntaxError(
              org.antlr.v4.runtime.Recognizer<?, ?> recognizer,
              Object offendingSymbol,
              int line,
              int column,
              String msg,
              org.antlr.v4.runtime.RecognitionException e) {
            errors[0]++;
          }
        });
    List<? extends Token> tokens = lexer.getAllTokens();
    return errors[0] == 0
        && tokens.size() == 1
        && tokens.getFirst().getType() == type
        && tokens.getFirst().getText().equals(text);
  }
}
