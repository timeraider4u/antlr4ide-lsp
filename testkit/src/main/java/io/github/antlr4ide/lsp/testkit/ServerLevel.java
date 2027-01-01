package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.core.Antlr4ideLanguageServer;
import io.github.antlr4ide.lsp.core.Diagnostics;
import io.github.antlr4ide.lsp.core.PackRegistry;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DiagnosticSeverity;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

/**
 * Through the server, as an editor gets it: a document is opened and the server is asked. This is
 * the only way the testkit runs a pack's features.
 */
record ServerLevel(LanguagePack pack, long timeoutSeconds) {

  /**
   * What the server shows for a whole document.
   *
   * @param errors the syntax errors, by position
   * @param highlight the highlighting, in the format of {@code .highlight}
   * @param outline the outline, in the format of {@code .outline}
   */
  record Results(List<ReportedError> errors, List<String> highlight, List<String> outline) {}

  private static final Comparator<ReportedError> BY_POSITION =
      Comparator.comparingInt(ReportedError::line).thenComparingInt(ReportedError::column);

  private final class Session implements AutoCloseable {
    final CompletableFuture<PublishDiagnosticsParams> diagnostics = new CompletableFuture<>();
    final Antlr4ideLanguageServer server =
        new Antlr4ideLanguageServer(PackRegistry.single(pack), c -> {});
    final InitializeResult initialized;
    final String uri;

    Session(Path path, String text) throws Exception {
      server.connect(new DiagnosticsClient(diagnostics));
      initialized = server.initialize(new InitializeParams()).get(timeoutSeconds, TimeUnit.SECONDS);
      uri = path.toAbsolutePath().toUri().toString();
      server
          .getTextDocumentService()
          .didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri, "plaintext", 1, text)));
    }

    TextDocumentIdentifier id() {
      return new TextDocumentIdentifier(uri);
    }

    @Override
    public void close() {
      server.getTextDocumentService().didClose(new DidCloseTextDocumentParams(id()));
    }
  }

  Results results(Path path, String text) throws Exception {
    try (var s = new Session(path, text)) {
      var errors =
          s.diagnostics.get(timeoutSeconds, TimeUnit.SECONDS).getDiagnostics().stream()
              .filter(ServerLevel::isSyntaxError)
              .map(d ->
                  new ReportedError(
                      d.getRange().getStart().getLine() + 1,
                      d.getRange().getStart().getCharacter() + 1,
                      d.getMessage().getLeft()))
              .sorted(BY_POSITION)
              .toList();
      var service = s.server.getTextDocumentService();
      var tokens =
          service
              .semanticTokensFull(new SemanticTokensParams(s.id()))
              .get(timeoutSeconds, TimeUnit.SECONDS);
      var legend = s.initialized.getCapabilities().getSemanticTokensProvider().getLegend();
      var symbols =
          service
              .documentSymbol(new DocumentSymbolParams(s.id()))
              .get(timeoutSeconds, TimeUnit.SECONDS)
              .stream()
              .map(Either::getRight)
              .toList();
      return new Results(
          errors, Expectations.highlight(tokens, legend, text), Expectations.outline(symbols));
    }
  }

  /** Syntax errors are the core's errors; warnings and other servers' diagnostics are not. */
  static boolean isSyntaxError(Diagnostic diagnostic) {
    return diagnostic.getSeverity() == DiagnosticSeverity.Error
        && Diagnostics.SOURCE.equals(diagnostic.getSource());
  }

  /** The labels offered at a position, sorted. */
  List<String> completion(Path path, String text, Position caret) throws Exception {
    try (var s = new Session(path, text)) {
      var result =
          s.server
              .getTextDocumentService()
              .completion(new CompletionParams(s.id(), caret))
              .get(timeoutSeconds, TimeUnit.SECONDS);
      List<CompletionItem> items =
          result.isLeft() ? result.getLeft() : result.getRight().getItems();
      return items.stream().map(CompletionItem::getLabel).sorted().toList();
    }
  }

  /** Where go to definition leads, as sorted 1-based "line:column" of each start. */
  List<String> definition(Path path, String text, Position caret) throws Exception {
    try (var s = new Session(path, text)) {
      var result =
          s.server
              .getTextDocumentService()
              .definition(new DefinitionParams(s.id(), caret))
              .get(timeoutSeconds, TimeUnit.SECONDS);
      if (result.isLeft()) {
        return starts(result.getLeft());
      }
      return starts(
          result.getRight().stream()
              .map(link -> new Location(link.getTargetUri(), link.getTargetSelectionRange()))
              .toList());
    }
  }

  /** The references, with the definition, as sorted 1-based "line:column" of each start. */
  List<String> references(Path path, String text, Position caret) throws Exception {
    try (var s = new Session(path, text)) {
      return starts(
          s.server
              .getTextDocumentService()
              .references(new ReferenceParams(s.id(), caret, new ReferenceContext(true)))
              .get(timeoutSeconds, TimeUnit.SECONDS));
    }
  }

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
