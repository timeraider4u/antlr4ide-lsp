package io.github.antlr4ide.lsp.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.TextDocumentService;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/**
 * Tracks open documents, publishes their syntax errors and answers requests about them.
 * Documents are synchronised in full and parsed again for each request; incremental changes,
 * caching and a typing pause come later (risk: large files, phase 2).
 */
final class DocumentService implements TextDocumentService {

    private record Document(String uri, int version, String text) {}

    private final PackRegistry packs;
    private final Supplier<LanguageClient> client;
    private final Map<String, Document> open = new ConcurrentHashMap<>();

    DocumentService(PackRegistry packs, Supplier<LanguageClient> client) {
        this.packs = packs;
        this.client = client;
    }

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        var item = params.getTextDocument();
        update(new Document(item.getUri(), item.getVersion(), item.getText()));
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        var changes = params.getContentChanges();
        if (changes.isEmpty()) {
            return;
        }
        // Full sync: the last change holds the whole text.
        var id = params.getTextDocument();
        update(new Document(id.getUri(), id.getVersion(), changes.getLast().getText()));
    }

    @Override
    public void didClose(DidCloseTextDocumentParams params) {
        String uri = params.getTextDocument().getUri();
        if (open.remove(uri) != null) {
            publish(uri, null, List.of());
        }
    }

    @Override
    public void didSave(DidSaveTextDocumentParams params) {
        // Nothing to do: the text is already known from didOpen and didChange.
    }

    @Override
    public CompletableFuture<SemanticTokens> semanticTokensFull(SemanticTokensParams params) {
        var result = withPack(params.getTextDocument().getUri())
                .map(d -> Highlighting.of(d.pack(), d.doc().text()))
                .orElseGet(() -> new SemanticTokens(List.of()));
        return CompletableFuture.completedFuture(result);
    }

    @Override
    public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(
            DocumentSymbolParams params) {
        List<Either<SymbolInformation, DocumentSymbol>> result = withPack(params.getTextDocument().getUri())
                .map(d -> Outline.of(d.pack(), DocumentParser.parse(d.pack(), d.doc().text()), d.doc().text()))
                .orElse(List.of())
                .stream()
                .map(Either::<SymbolInformation, DocumentSymbol>forRight)
                .toList();
        return CompletableFuture.completedFuture(result);
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        List<CompletionItem> items = withPack(params.getTextDocument().getUri())
                .map(d -> Completion.at(d.pack(), d.doc().text(), params.getPosition()))
                .orElse(List.of());
        return CompletableFuture.completedFuture(Either.forLeft(items));
    }

    private record DocumentWithPack(Document doc, LanguagePack pack) {}

    private Optional<DocumentWithPack> withPack(String uri) {
        Document doc = open.get(uri);
        if (doc == null) {
            return Optional.empty();
        }
        return packs.forUri(uri).map(pack -> new DocumentWithPack(doc, pack));
    }

    private void update(Document doc) {
        open.put(doc.uri(), doc);
        packs.forUri(doc.uri()).ifPresent(pack -> {
            var result = DocumentParser.parse(pack, doc.text());
            publish(doc.uri(), doc.version(), Diagnostics.of(result.errors(), doc.text()));
        });
    }

    private void publish(String uri, Integer version, List<org.eclipse.lsp4j.Diagnostic> diagnostics) {
        var c = client.get();
        if (c != null) {
            c.publishDiagnostics(new PublishDiagnosticsParams(uri, diagnostics, version));
        }
    }
}
