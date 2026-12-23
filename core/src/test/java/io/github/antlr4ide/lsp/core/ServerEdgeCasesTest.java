package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.junit.jupiter.api.Test;

/** Requests the server gets without what it usually has: an open document, a context, a client. */
class ServerEdgeCasesTest {

  private static final String URI = "file:///x.expr";
  private static final String TEXT = "var a = a + a()";

  private final TestClient client = new TestClient();
  private final Antlr4ideLanguageServer server = connectedServer();
  private final TextDocumentService documents = server.getTextDocumentService();

  private Antlr4ideLanguageServer connectedServer() {
    var s = new Antlr4ideLanguageServer(PackRegistry.of(new ExprPack()), code -> {});
    s.connect(client);
    return s;
  }

  private static TextDocumentIdentifier id() {
    return new TextDocumentIdentifier(URI);
  }

  private void open(String uri, String text) {
    documents.didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri, "expr", 1, text)));
  }

  @Test
  void requestsAboutDocumentsThatAreNotOpenGetEmptyAnswers() throws Exception {
    var caret = new Position(0, 8);
    assertEquals(
        List.of(), documents.documentHighlight(new DocumentHighlightParams(id(), caret)).get());
    assertNull(documents.prepareRename(new PrepareRenameParams(id(), caret)).get());
    assertNull(documents.rename(new RenameParams(id(), caret, "total")).get());
    assertEquals(
        List.of(), documents.completion(new CompletionParams(id(), caret)).get().getLeft());
    assertEquals(
        List.of(), documents.definition(new DefinitionParams(id(), caret)).get().getLeft());
    assertEquals(
        List.of(), documents.semanticTokensFull(new SemanticTokensParams(id())).get().getData());
  }

  @Test
  void referencesWithoutAContextIncludeTheDeclaration() throws Exception {
    open(URI, TEXT);
    var params = new ReferenceParams();
    params.setTextDocument(id());
    params.setPosition(new Position(0, 8));
    assertEquals(3, documents.references(params).get().size());
  }

  @Test
  void documentsOpenedBeforeAClientConnectsAreStillTracked() throws Exception {
    var unconnected = new Antlr4ideLanguageServer(PackRegistry.of(new ExprPack()), code -> {});
    var service = unconnected.getTextDocumentService();
    service.didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(URI, "expr", 1, TEXT)));
    assertTrue(client.diagnostics.isEmpty());
    assertEquals(
        3,
        service
            .documentHighlight(new DocumentHighlightParams(id(), new Position(0, 8)))
            .get()
            .size());
  }
}
