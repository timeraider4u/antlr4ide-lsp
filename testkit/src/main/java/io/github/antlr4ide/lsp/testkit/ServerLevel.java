package io.github.antlr4ide.lsp.testkit;

import io.github.antlr4ide.lsp.core.Antlr4ideLanguageServer;
import io.github.antlr4ide.lsp.core.PackRegistry;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

/** Through the server, as an editor gets it: a document is opened and the server is asked. */
record ServerLevel(LanguagePack pack, long timeoutSeconds) implements Level {

  private final class Session implements AutoCloseable {
    final CompletableFuture<PublishDiagnosticsParams> diagnostics = new CompletableFuture<>();
    final Antlr4ideLanguageServer server =
        new Antlr4ideLanguageServer(PackRegistry.single(pack), c -> {});
    final String uri;

    Session(Path path, String text) throws Exception {
      server.connect(new DiagnosticsClient(diagnostics));
      server.initialize(new InitializeParams()).get(timeoutSeconds, TimeUnit.SECONDS);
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

  @Override
  public List<ReportedError> errors(Path path, String text) throws Exception {
    try (var s = new Session(path, text)) {
      return s.diagnostics.get(timeoutSeconds, TimeUnit.SECONDS).getDiagnostics().stream()
          .map(d ->
              new ReportedError(
                  d.getRange().getStart().getLine() + 1,
                  d.getRange().getStart().getCharacter() + 1,
                  d.getMessage().getLeft()))
          .sorted(Level.BY_POSITION)
          .toList();
    }
  }

  @Override
  public List<String> highlight(Path path, String text) throws Exception {
    try (var s = new Session(path, text)) {
      var tokens =
          s.server
              .getTextDocumentService()
              .semanticTokensFull(new SemanticTokensParams(s.id()))
              .get(timeoutSeconds, TimeUnit.SECONDS);
      var legend =
          s.server
              .initialize(new InitializeParams())
              .get()
              .getCapabilities()
              .getSemanticTokensProvider()
              .getLegend();
      return Expectations.highlight(tokens, legend, text);
    }
  }

  @Override
  public List<String> outline(Path path, String text) throws Exception {
    try (var s = new Session(path, text)) {
      var symbols =
          s
              .server
              .getTextDocumentService()
              .documentSymbol(new DocumentSymbolParams(s.id()))
              .get(timeoutSeconds, TimeUnit.SECONDS)
              .stream()
              .map(Either::getRight)
              .toList();
      return Expectations.outline(symbols);
    }
  }

  @Override
  public List<String> completion(Path path, String text, Position caret) throws Exception {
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

  @Override
  public List<String> definition(Path path, String text, Position caret) throws Exception {
    try (var s = new Session(path, text)) {
      var result =
          s.server
              .getTextDocumentService()
              .definition(new DefinitionParams(s.id(), caret))
              .get(timeoutSeconds, TimeUnit.SECONDS);
      if (result.isLeft()) {
        return Level.starts(result.getLeft());
      }
      return Level.starts(
          result.getRight().stream()
              .map(link -> new Location(link.getTargetUri(), link.getTargetSelectionRange()))
              .toList());
    }
  }

  @Override
  public List<String> references(Path path, String text, Position caret) throws Exception {
    try (var s = new Session(path, text)) {
      return Level.starts(
          s.server
              .getTextDocumentService()
              .references(new ReferenceParams(s.id(), caret, new ReferenceContext(true)))
              .get(timeoutSeconds, TimeUnit.SECONDS));
    }
  }
}
