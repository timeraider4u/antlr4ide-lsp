package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightKind;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.TextDocumentContentChangeEvent;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.VersionedTextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.junit.jupiter.api.Test;

/** The server's protocol methods, called the way lsp4j calls them, with the Expr test pack. */
class LanguageServerTest {

  private static final String URI = "file:///x.expr";
  // 0123456789012345678
  // var a = a + a()
  private static final String TEXT = "var a = a + a()";

  private final List<Integer> exitCodes = new CopyOnWriteArrayList<>();
  private final TestClient client = new TestClient();
  private final Antlr4ideLanguageServer server = connectedServer();
  private final TextDocumentService documents = server.getTextDocumentService();

  private Antlr4ideLanguageServer connectedServer() {
    var s = new Antlr4ideLanguageServer(PackRegistry.of(new ExprPack()), exitCodes::add);
    s.connect(client);
    return s;
  }

  private static TextDocumentIdentifier id() {
    return new TextDocumentIdentifier(URI);
  }

  private static Range range(int from, int to) {
    return new Range(new Position(0, from), new Position(0, to));
  }

  private void open(String uri, String text) {
    documents.didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri, "expr", 1, text)));
  }

  private void change(int version, String... texts) {
    var changes = List.of(texts).stream().map(TextDocumentContentChangeEvent::new).toList();
    documents.didChange(
        new DidChangeTextDocumentParams(
            new VersionedTextDocumentIdentifier(URI, version), changes));
  }

  @Test
  void initializedLogsTheServerAndItsPacks() {
    server.initialized(new InitializedParams());
    assertEquals(1, client.logs.size());
    String message = client.logs.getFirst().getMessage();
    assertTrue(message.startsWith(Antlr4ideLanguageServer.NAME + " "), message);
    assertTrue(message.endsWith("packs: [expr]"), message);
  }

  @Test
  void initializedBeforeAClientConnectsLogsNothing() {
    var unconnected = new Antlr4ideLanguageServer(PackRegistry.of(new ExprPack()), exitCodes::add);
    unconnected.initialized(new InitializedParams());
    assertTrue(client.logs.isEmpty());
  }

  @Test
  void exitCodeIsZeroOnlyAfterShutdown() throws Exception {
    server.exit();
    assertNull(server.shutdown().get());
    server.exit();
    assertEquals(List.of(1, 0), exitCodes);
  }

  @Test
  void workspaceNotificationsAreAccepted() {
    var workspace = server.getWorkspaceService();
    workspace.didChangeConfiguration(new DidChangeConfigurationParams(new Object()));
    workspace.didChangeWatchedFiles(new DidChangeWatchedFilesParams(List.of()));
    assertTrue(client.diagnostics.isEmpty());
  }

  @Test
  void changeUsesTheLastTextAndPublishesItsErrors() throws Exception {
    open(URI, "var a =");
    var opened = client.diagnostics.take();
    assertEquals(1, opened.getVersion());
    assertEquals(1, opened.getDiagnostics().size());

    // Full sync: earlier changes in the same notification are replaced by the last one.
    change(2, "var a = (", TEXT);
    var changed = client.diagnostics.take();
    assertEquals(2, changed.getVersion());
    assertEquals(List.of(), changed.getDiagnostics());
    assertEquals(
        3,
        documents
            .documentHighlight(new DocumentHighlightParams(id(), new Position(0, 4)))
            .get()
            .size());
  }

  @Test
  void changeWithoutTextAndSaveDoNothing() throws Exception {
    open(URI, TEXT);
    client.diagnostics.take();
    change(2);
    documents.didSave(new DidSaveTextDocumentParams(id()));
    assertTrue(client.diagnostics.isEmpty());
  }

  @Test
  void closePublishesNoErrorsOnlyForTrackedDocuments() throws Exception {
    documents.didClose(new DidCloseTextDocumentParams(id()));
    assertTrue(client.diagnostics.isEmpty());

    open(URI, "var a =");
    client.diagnostics.take();
    documents.didClose(new DidCloseTextDocumentParams(id()));
    var closed = client.diagnostics.take();
    assertNull(closed.getVersion());
    assertEquals(List.of(), closed.getDiagnostics());
  }

  @Test
  void filesWithoutAPackAreNotTracked() throws Exception {
    open("file:///x.txt", TEXT);
    assertTrue(client.diagnostics.isEmpty());
    var highlights =
        documents.documentHighlight(
            new DocumentHighlightParams(
                new TextDocumentIdentifier("file:///x.txt"), new Position(0, 4)));
    assertEquals(List.of(), highlights.get());
  }

  @Test
  void highlightsMarkTheDefinitionAsWrite() throws Exception {
    open(URI, TEXT);
    assertEquals(
        List.of(
            new DocumentHighlight(range(4, 5), DocumentHighlightKind.Write),
            new DocumentHighlight(range(8, 9), DocumentHighlightKind.Read),
            new DocumentHighlight(range(12, 13), DocumentHighlightKind.Read)),
        documents.documentHighlight(new DocumentHighlightParams(id(), new Position(0, 8))).get());
  }

  @Test
  void prepareRenameGivesTheNameUnderTheCaret() throws Exception {
    open(URI, TEXT);
    var onName = documents.prepareRename(new PrepareRenameParams(id(), new Position(0, 9))).get();
    assertEquals(range(8, 9), onName.getSecond().getRange());
    assertNull(documents.prepareRename(new PrepareRenameParams(id(), new Position(0, 1))).get());
  }

  @Test
  void renameEditsEveryOccurrence() throws Exception {
    open(URI, TEXT);
    var edit = documents.rename(new RenameParams(id(), new Position(0, 8), "total")).get();
    var edits = edit.getChanges().get(URI);
    assertEquals(3, edits.size());
    assertTrue(edits.stream().allMatch(e -> e.getNewText().equals("total")));
    assertNull(documents.rename(new RenameParams(id(), new Position(0, 1), "total")).get());
  }

  @Test
  void renameToANameThatReadsDifferentlyIsAnInvalidParamsError() {
    open(URI, TEXT);
    var future = documents.rename(new RenameParams(id(), new Position(0, 8), "two words"));
    var thrown = assertThrows(ExecutionException.class, future::get);
    var error = assertInstanceOf(ResponseErrorException.class, thrown.getCause());
    assertEquals(ResponseErrorCode.InvalidParams.getValue(), error.getResponseError().getCode());
  }

  @Test
  void requestsAboutDocumentsThatAreNotOpenGetEmptyAnswers() throws Exception {
    var caret = new Position(0, 8);
    assertEquals(
        List.of(), documents.documentHighlight(new DocumentHighlightParams(id(), caret)).get());
    assertNull(documents.prepareRename(new PrepareRenameParams(id(), caret)).get());
    assertNull(documents.rename(new RenameParams(id(), caret, "total")).get());
    assertEquals(
        List.of(), documents.semanticTokensFull(new SemanticTokensParams(id())).get().getData());
  }
}
