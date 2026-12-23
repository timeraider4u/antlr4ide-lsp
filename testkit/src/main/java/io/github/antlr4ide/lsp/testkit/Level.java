package io.github.antlr4ide.lsp.testkit;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;

/**
 * One way of running a pack over an example: the core functions directly, or through the server.
 */
sealed interface Level permits DirectLevel, ServerLevel {

  Comparator<ReportedError> BY_POSITION =
      Comparator.comparingInt(ReportedError::line).thenComparingInt(ReportedError::column);

  List<ReportedError> errors(Path path, String text) throws Exception;

  List<String> highlight(Path path, String text) throws Exception;

  List<String> outline(Path path, String text) throws Exception;

  /** The labels offered at a position, sorted. */
  List<String> completion(Path path, String text, Position caret) throws Exception;

  /** Where go to definition leads, as sorted 1-based "line:column" of each start. */
  List<String> definition(Path path, String text, Position caret) throws Exception;

  /** The references, with the definition, as sorted 1-based "line:column" of each start. */
  List<String> references(Path path, String text, Position caret) throws Exception;

  static List<String> starts(List<? extends Location> locations) {
    return locations.stream()
        .map(l ->
            (l.getRange().getStart().getLine() + 1)
                + ":"
                + (l.getRange().getStart().getCharacter() + 1))
        .sorted(NavigationExpectation::compare)
        .toList();
  }
}
