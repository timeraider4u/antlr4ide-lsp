package at.jku.weiner.kefax.dotconfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.core.Antlr4ideLanguageServer;
import io.github.antlr4ide.lsp.core.Highlighting;
import io.github.antlr4ide.lsp.core.PackRegistry;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The editor features for .config files, requested through the server as an editor does. */
class DotconfigFeaturesTest {

  private static final String URI = "file:///work/linux/.config";
  private static final String TEXT =
      """
      #
      # General setup
      #
      CONFIG_LOCALVERSION="-test"
      # CONFIG_COMPILE_TEST is not set
      CONFIG_BTRFS_FS=m
      CONFIG_A=
      CONFIG_B=y
      """;

  private Antlr4ideLanguageServer server;

  @BeforeEach
  void open() throws Exception {
    server = new Antlr4ideLanguageServer(PackRegistry.of(new DotconfigPack()), code -> {});
    server.connect(new SilentClient());
    server.initialize(new InitializeParams()).get();
    server
        .getTextDocumentService()
        .didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(URI, "dotconfig", 1, TEXT)));
  }

  private List<String> completionLabels(int line, int character) throws Exception {
    var result =
        server
            .getTextDocumentService()
            .completion(
                new CompletionParams(
                    new TextDocumentIdentifier(URI), new Position(line, character)))
            .get();
    return result.getLeft().stream().map(CompletionItem::getLabel).sorted().toList();
  }

  @Test
  void valuesAreOfferedAfterTheEqualsSign() throws Exception {
    assertEquals(List.of("m", "n", "y"), completionLabels(6, 9));
  }

  @Test
  void aTypedValueIsCompletedAndReplaced() throws Exception {
    assertEquals(List.of("y"), completionLabels(7, 10));
    var item =
        server
            .getTextDocumentService()
            .completion(new CompletionParams(new TextDocumentIdentifier(URI), new Position(7, 10)))
            .get()
            .getLeft()
            .getFirst();
    assertEquals(
        new Range(new Position(7, 9), new Position(7, 10)),
        item.getTextEdit().getLeft().getRange());
  }

  @Test
  void completionWorksAfterAnEarlierSyntaxError() throws Exception {
    // Line 6, CONFIG_A=, has no value. Line 7 still completes.
    assertEquals(List.of("y"), completionLabels(7, 10));
    assertEquals(List.of("m", "n", "y"), completionLabels(7, 9));
  }

  @Test
  void completionWorksRightAfterABrokenLine() throws Exception {
    var text = "CONFIG_A=yes\nCONFIG_B=";
    server
        .getTextDocumentService()
        .didOpen(
            new DidOpenTextDocumentParams(
                new TextDocumentItem("file:///work/b/.config", "dotconfig", 1, text)));
    var items =
        server
            .getTextDocumentService()
            .completion(
                new CompletionParams(
                    new TextDocumentIdentifier("file:///work/b/.config"), new Position(1, 9)))
            .get()
            .getLeft();
    assertEquals(
        List.of("m", "n", "y"), items.stream().map(CompletionItem::getLabel).sorted().toList());
  }

  @Test
  void nothingIsOfferedInsideAComment() throws Exception {
    assertEquals(List.of(), completionLabels(1, 5));
    assertEquals(List.of(), completionLabels(4, 10));
  }

  @Test
  void nothingIsOfferedWhereOnlyANameFits() throws Exception {
    // A name has no fixed text; offering symbol names comes later.
    assertEquals(List.of(), completionLabels(8, 0));
  }

  @Test
  void equalsSignTriggersCompletion() throws Exception {
    var capabilities = server.initialize(new InitializeParams()).get().getCapabilities();
    assertEquals(List.of("="), capabilities.getCompletionProvider().getTriggerCharacters());
    assertTrue(capabilities.getDocumentSymbolProvider().getLeft());
    assertEquals(Highlighting.LEGEND, capabilities.getSemanticTokensProvider().getLegend());
  }

  @Test
  void outlineListsEverySymbolIncludingThoseNotSet() throws Exception {
    List<DocumentSymbol> symbols =
        server
            .getTextDocumentService()
            .documentSymbol(new DocumentSymbolParams(new TextDocumentIdentifier(URI)))
            .get()
            .stream()
            .map(Either::getRight)
            .toList();
    assertEquals(
        List.of(
            "CONFIG_LOCALVERSION",
            "CONFIG_COMPILE_TEST",
            "CONFIG_BTRFS_FS",
            "CONFIG_A",
            "CONFIG_B"),
        symbols.stream().map(DocumentSymbol::getName).toList());
    // The name inside "# CONFIG_COMPILE_TEST is not set" is selected, not the whole comment.
    assertEquals(
        new Range(new Position(4, 2), new Position(4, 21)), symbols.get(1).getSelectionRange());
    assertEquals(new Range(new Position(4, 0), new Position(4, 32)), symbols.get(1).getRange());
  }

  @Test
  void everyLineIsHighlighted() throws Exception {
    var data =
        server
            .getTextDocumentService()
            .semanticTokensFull(new SemanticTokensParams(new TextDocumentIdentifier(URI)))
            .get()
            .getData();
    // Five entries per token. Line 4, CONFIG_LOCALVERSION="-test": name, '=', string.
    // Lines 1-3 hold one comment each, so the name on line 4 is the fourth token.
    int types = Highlighting.LEGEND.getTokenTypes().size();
    var lines = new java.util.ArrayList<Integer>();
    int line = 0;
    for (int i = 0; i < data.size(); i += 5) {
      line += data.get(i);
      lines.add(line);
      assertTrue(data.get(i + 3) < types);
    }
    assertEquals(List.of(0, 1, 2, 3, 3, 3, 4, 5, 5, 5, 6, 6, 7, 7, 7), lines);
    assertEquals("comment", Highlighting.LEGEND.getTokenTypes().get(data.get(3)));
    assertEquals("variable", Highlighting.LEGEND.getTokenTypes().get(data.get(15 + 3)));
    assertEquals("string", Highlighting.LEGEND.getTokenTypes().get(data.get(25 + 3)));
    assertEquals("keyword", Highlighting.LEGEND.getTokenTypes().get(data.get(45 + 3)));
  }

  @Test
  void renameChangesASymbolSetAndNotSetAlike() throws Exception {
    // The same symbol defined twice: rename changes both, the one not set inside its comment.
    var uri = "file:///work/c/.config";
    var text = "CONFIG_A=y\n# CONFIG_A is not set\n";
    var documents = server.getTextDocumentService();
    documents.didOpen(
        new DidOpenTextDocumentParams(new TextDocumentItem(uri, "dotconfig", 1, text)));
    var edit =
        documents
            .rename(
                new RenameParams(new TextDocumentIdentifier(uri), new Position(0, 3), "CONFIG_B"))
            .get();
    assertEquals(
        List.of(
            new Range(new Position(0, 0), new Position(0, 8)),
            new Range(new Position(1, 2), new Position(1, 10))),
        edit.getChanges().get(uri).stream().map(TextEdit::getRange).toList());
  }

  private static final class SilentClient implements LanguageClient {
    @Override
    public void telemetryEvent(Object object) {}

    @Override
    public void publishDiagnostics(PublishDiagnosticsParams diagnostics) {}

    @Override
    public void showMessage(MessageParams messageParams) {}

    @Override
    public CompletableFuture<MessageActionItem> showMessageRequest(
        ShowMessageRequestParams requestParams) {
      return CompletableFuture.completedFuture(null);
    }

    @Override
    public void logMessage(MessageParams message) {}
  }
}
