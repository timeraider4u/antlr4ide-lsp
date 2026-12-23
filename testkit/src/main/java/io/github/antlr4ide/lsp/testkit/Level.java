package io.github.antlr4ide.lsp.testkit;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionParams;
import org.eclipse.lsp4j.DefinitionParams;
import org.eclipse.lsp4j.Location;
import org.eclipse.lsp4j.ReferenceContext;
import org.eclipse.lsp4j.ReferenceParams;
import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.DocumentSymbolParams;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.SemanticTokensParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageClient;

import io.github.antlr4ide.lsp.core.Antlr4ideLanguageServer;
import io.github.antlr4ide.lsp.core.Completion;
import io.github.antlr4ide.lsp.core.DocumentParser;
import io.github.antlr4ide.lsp.core.Highlighting;
import io.github.antlr4ide.lsp.core.Navigation;
import io.github.antlr4ide.lsp.core.Outline;
import io.github.antlr4ide.lsp.core.PackRegistry;
import io.github.antlr4ide.lsp.core.Symbols;
import io.github.antlr4ide.lsp.pack.LanguagePack;

/** One way of running a pack over an example: the core functions directly, or through the server. */
sealed interface Level {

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
                .map(l -> (l.getRange().getStart().getLine() + 1) + ":" + (l.getRange().getStart().getCharacter() + 1))
                .sorted(NavigationExpectation::compare)
                .toList();
    }

    /** The core functions, without the protocol: fast, and the first place to look when a test fails. */
    record Direct(LanguagePack pack) implements Level {

        @Override
        public List<ReportedError> errors(Path path, String text) {
            return DocumentParser.parse(pack, text).errors().stream()
                    .map(e -> new ReportedError(e.line(), e.column() + 1, e.message()))
                    .sorted(BY_POSITION)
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
            return Completion.at(pack, text, caret).stream().map(CompletionItem::getLabel).sorted().toList();
        }

        private Symbols symbols(String text) {
            return Symbols.of(pack, DocumentParser.parse(pack, text), text);
        }

        @Override
        public List<String> definition(Path path, String text, Position caret) {
            return starts(Navigation.definition(symbols(text), path.toUri().toString(), caret));
        }

        @Override
        public List<String> references(Path path, String text, Position caret) {
            return starts(Navigation.references(symbols(text), path.toUri().toString(), caret, true));
        }
    }

    /** Through the server, as an editor gets it: a document is opened and the server is asked. */
    record Server(LanguagePack pack, long timeoutSeconds) implements Level {

        private final class Session implements AutoCloseable {
            final CompletableFuture<PublishDiagnosticsParams> diagnostics = new CompletableFuture<>();
            final Antlr4ideLanguageServer server = new Antlr4ideLanguageServer(PackRegistry.single(pack), c -> {});
            final String uri;

            Session(Path path, String text) throws Exception {
                server.connect(new DiagnosticsClient(diagnostics));
                server.initialize(new InitializeParams()).get(timeoutSeconds, TimeUnit.SECONDS);
                uri = path.toAbsolutePath().toUri().toString();
                server.getTextDocumentService().didOpen(
                        new DidOpenTextDocumentParams(new TextDocumentItem(uri, "plaintext", 1, text)));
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
                        .map(d -> new ReportedError(d.getRange().getStart().getLine() + 1,
                                d.getRange().getStart().getCharacter() + 1, d.getMessage().getLeft()))
                        .sorted(BY_POSITION)
                        .toList();
            }
        }

        @Override
        public List<String> highlight(Path path, String text) throws Exception {
            try (var s = new Session(path, text)) {
                var tokens = s.server.getTextDocumentService().semanticTokensFull(new SemanticTokensParams(s.id()))
                        .get(timeoutSeconds, TimeUnit.SECONDS);
                var legend = s.server.initialize(new InitializeParams()).get().getCapabilities()
                        .getSemanticTokensProvider().getLegend();
                return Expectations.highlight(tokens, legend, text);
            }
        }

        @Override
        public List<String> outline(Path path, String text) throws Exception {
            try (var s = new Session(path, text)) {
                var symbols = s.server.getTextDocumentService().documentSymbol(new DocumentSymbolParams(s.id()))
                        .get(timeoutSeconds, TimeUnit.SECONDS).stream().map(Either::getRight).toList();
                return Expectations.outline(symbols);
            }
        }

        @Override
        public List<String> completion(Path path, String text, Position caret) throws Exception {
            try (var s = new Session(path, text)) {
                var result = s.server.getTextDocumentService().completion(new CompletionParams(s.id(), caret))
                        .get(timeoutSeconds, TimeUnit.SECONDS);
                List<CompletionItem> items = result.isLeft() ? result.getLeft() : result.getRight().getItems();
                return items.stream().map(CompletionItem::getLabel).sorted().toList();
            }
        }

        @Override
        public List<String> definition(Path path, String text, Position caret) throws Exception {
            try (var s = new Session(path, text)) {
                var result = s.server.getTextDocumentService().definition(new DefinitionParams(s.id(), caret))
                        .get(timeoutSeconds, TimeUnit.SECONDS);
                if (result.isLeft()) {
                    return starts(result.getLeft());
                }
                return starts(result.getRight().stream()
                        .map(link -> new Location(link.getTargetUri(), link.getTargetSelectionRange()))
                        .toList());
            }
        }

        @Override
        public List<String> references(Path path, String text, Position caret) throws Exception {
            try (var s = new Session(path, text)) {
                return starts(s.server.getTextDocumentService()
                        .references(new ReferenceParams(s.id(), caret, new ReferenceContext(true)))
                        .get(timeoutSeconds, TimeUnit.SECONDS));
            }
        }
    }

    record DiagnosticsClient(CompletableFuture<PublishDiagnosticsParams> received) implements LanguageClient {
        @Override
        public void publishDiagnostics(PublishDiagnosticsParams params) {
            received.complete(params);
        }

        @Override
        public void telemetryEvent(Object object) {}

        @Override
        public void showMessage(MessageParams params) {}

        @Override
        public CompletableFuture<MessageActionItem> showMessageRequest(ShowMessageRequestParams params) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void logMessage(MessageParams params) {}
    }
}
