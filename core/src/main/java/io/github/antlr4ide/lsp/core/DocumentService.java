package io.github.antlr4ide.lsp.core;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionList;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Diagnostic;
import org.eclipse.lsp4j.DidChangeTextDocumentParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DidSaveTextDocumentParams;
import org.eclipse.lsp4j.DocumentHighlight;
import org.eclipse.lsp4j.DocumentHighlightParams;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.LocationLink;
import org.eclipse.lsp4j.PrepareRenameDefaultBehavior;
import org.eclipse.lsp4j.PrepareRenameParams;
import org.eclipse.lsp4j.PrepareRenameResult;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.RenameParams;
import org.eclipse.lsp4j.SemanticTokens;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.SymbolInformation;
import org.eclipse.lsp4j.WorkspaceEdit;
import org.eclipse.lsp4j.jsonrpc.ResponseErrorException;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.jsonrpc.messages.Either3;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseError;
import org.eclipse.lsp4j.jsonrpc.messages.ResponseErrorCode;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.TextDocumentService;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/**
 * Tracks open documents, publishes their syntax errors and answers requests about them.
 * Documents are synchronised in full. Each version is parsed once, when first needed, and its
 * parse tree and symbols are shared by all requests until the text changes.
 */
final class DocumentService implements TextDocumentService {

    /** An open document with a pack, and what is known about its current text. */
    private static final class Document {
        final String uri;
        final int version;
        final String text;
        final LanguagePack pack;
        private ParseResult parsed;
        private Symbols symbols;

        Document(String uri, int version, String text, LanguagePack pack) {
            this.uri = uri;
            this.version = version;
            this.text = text;
            this.pack = pack;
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

    private final PackRegistry packs;
    private final Supplier<LanguageClient> client;
    /** Open documents that a pack handles. Others are not tracked. */
    private final Map<String, Document> open = new ConcurrentHashMap<>();

    DocumentService(PackRegistry packs, Supplier<LanguageClient> client) {
        this.packs = packs;
        this.client = client;
    }

    @Override
    public void didOpen(DidOpenTextDocumentParams params) {
        var item = params.getTextDocument();
        update(item.getUri(), item.getVersion(), item.getText());
    }

    @Override
    public void didChange(DidChangeTextDocumentParams params) {
        var changes = params.getContentChanges();
        if (changes.isEmpty()) {
            return;
        }
        // Full sync: the last change holds the whole text.
        var id = params.getTextDocument();
        update(id.getUri(), id.getVersion(), changes.getLast().getText());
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
        return answer(params.getTextDocument().getUri(), d -> Highlighting.of(d.pack, d.text),
                () -> new SemanticTokens(List.of()));
    }

    @Override
    public CompletableFuture<List<Either<SymbolInformation, DocumentSymbol>>> documentSymbol(
            DocumentSymbolParams params) {
        return answer(params.getTextDocument().getUri(),
                d -> Outline.of(d.pack, d.parsed(), d.text).stream()
                        .map(Either::<SymbolInformation, DocumentSymbol>forRight)
                        .toList(),
                List::of);
    }

    @Override
    public CompletableFuture<Either<List<CompletionItem>, CompletionList>> completion(CompletionParams params) {
        return answer(params.getTextDocument().getUri(),
                d -> Either.<List<CompletionItem>, CompletionList>forLeft(
                        Completion.at(d.pack, d.text, params.getPosition())),
                () -> Either.forLeft(List.of()));
    }

    @Override
    public CompletableFuture<Either<List<? extends Location>, List<? extends LocationLink>>> definition(
            DefinitionParams params) {
        return answer(params.getTextDocument().getUri(),
                d -> Either.<List<? extends Location>, List<? extends LocationLink>>forLeft(
                        Navigation.definition(d.symbols(), d.uri, params.getPosition())),
                () -> Either.forLeft(List.of()));
    }

    @Override
    public CompletableFuture<List<? extends Location>> references(ReferenceParams params) {
        boolean includeDeclaration = params.getContext() == null || params.getContext().isIncludeDeclaration();
        return answer(params.getTextDocument().getUri(),
                d -> Navigation.references(d.symbols(), d.uri, params.getPosition(), includeDeclaration),
                List::of);
    }

    @Override
    public CompletableFuture<List<? extends DocumentHighlight>> documentHighlight(DocumentHighlightParams params) {
        return answer(params.getTextDocument().getUri(),
                d -> Navigation.highlights(d.symbols(), params.getPosition()), List::of);
    }

    @Override
    public CompletableFuture<Either3<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>> prepareRename(
            PrepareRenameParams params) {
        return answer(params.getTextDocument().getUri(),
                d -> Navigation.prepareRename(d.symbols(), params.getPosition())
                        .map(Either3::<Range, PrepareRenameResult, PrepareRenameDefaultBehavior>forSecond)
                        .orElse(null),
                () -> null);
    }

    @Override
    public CompletableFuture<WorkspaceEdit> rename(RenameParams params) {
        return answer(params.getTextDocument().getUri(), d -> {
            try {
                return Navigation.rename(d.pack, d.symbols(), d.uri, params.getPosition(), params.getNewName())
                        .orElse(null);
            } catch (IllegalArgumentException e) {
                throw new ResponseErrorException(
                        new ResponseError(ResponseErrorCode.InvalidParams, e.getMessage(), null));
            }
        }, () -> null);
    }

    /** Answers from the document, or with the fallback if it is not open or has no pack. */
    private <T> CompletableFuture<T> answer(String uri, Function<Document, T> answer, Supplier<T> fallback) {
        Document doc = open.get(uri);
        try {
            return CompletableFuture.completedFuture(doc == null ? fallback.get() : answer.apply(doc));
        } catch (RuntimeException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private void update(String uri, int version, String text) {
        Optional<LanguagePack> pack = packs.forUri(uri);
        if (pack.isEmpty()) {
            return;
        }
        var doc = new Document(uri, version, text, pack.get());
        open.put(uri, doc);
        publish(uri, version, Diagnostics.of(doc.parsed().errors(), text));
    }

    private void publish(String uri, Integer version, List<Diagnostic> diagnostics) {
        var c = client.get();
        if (c != null) {
            c.publishDiagnostics(new PublishDiagnosticsParams(uri, diagnostics, version));
        }
    }
}
