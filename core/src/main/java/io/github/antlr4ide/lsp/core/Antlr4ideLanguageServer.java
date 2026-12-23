package io.github.antlr4ide.lsp.core;

import java.util.concurrent.CompletableFuture;
import java.util.function.IntConsumer;

import org.eclipse.lsp4j.CompletionOptions;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializeResult;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.MessageType;
import org.eclipse.lsp4j.SemanticTokensWithRegistrationOptions;
import org.eclipse.lsp4j.RenameOptions;
import org.eclipse.lsp4j.ServerCapabilities;
import org.eclipse.lsp4j.ServerInfo;
import org.eclipse.lsp4j.TextDocumentSyncKind;
import org.eclipse.lsp4j.services.LanguageClient;
import org.eclipse.lsp4j.services.LanguageClientAware;
import org.eclipse.lsp4j.services.LanguageServer;
import org.eclipse.lsp4j.services.TextDocumentService;
import org.eclipse.lsp4j.services.WorkspaceService;

import io.github.antlr4ide.lsp.pack.LanguagePack;

/** The language server: protocol lifecycle, with documents handled by {@link DocumentService}. */
public final class Antlr4ideLanguageServer implements LanguageServer, LanguageClientAware {

    public static final String NAME = "antlr4ide-lsp";

    private final PackRegistry packs;
    private final DocumentService documents;
    private final WorkspaceService workspace = new NoOpWorkspaceService();
    private final IntConsumer exit;
    private volatile LanguageClient client;
    private volatile boolean shutdown;

    /**
     * @param packs the packs this server uses
     * @param exit called with the exit code when the client sends {@code exit}
     */
    public Antlr4ideLanguageServer(PackRegistry packs, IntConsumer exit) {
        this.packs = packs;
        this.documents = new DocumentService(packs, () -> client);
        this.exit = exit;
    }

    public static String version() {
        String v = Antlr4ideLanguageServer.class.getPackage().getImplementationVersion();
        return v != null ? v : "dev";
    }

    @Override
    public void connect(LanguageClient client) {
        this.client = client;
    }

    @Override
    public CompletableFuture<InitializeResult> initialize(InitializeParams params) {
        var capabilities = new ServerCapabilities();
        capabilities.setTextDocumentSync(TextDocumentSyncKind.Full);
        capabilities.setDocumentSymbolProvider(true);
        capabilities.setDefinitionProvider(true);
        capabilities.setReferencesProvider(true);
        capabilities.setDocumentHighlightProvider(true);
        capabilities.setRenameProvider(new RenameOptions(true));
        capabilities.setSemanticTokensProvider(new SemanticTokensWithRegistrationOptions(Highlighting.LEGEND, true));
        var triggers = packs.packs().stream()
                .flatMap(p -> p.completionTriggerCharacters().stream())
                .distinct()
                .toList();
        capabilities.setCompletionProvider(new CompletionOptions(false, triggers));
        return CompletableFuture.completedFuture(
                new InitializeResult(capabilities, new ServerInfo(NAME, version())));
    }

    @Override
    public void initialized(InitializedParams params) {
        var ids = packs.packs().stream().map(LanguagePack::id).toList();
        var c = client;
        if (c != null) {
            c.logMessage(new MessageParams(MessageType.Info,
                    NAME + " " + version() + " on Java " + Runtime.version() + ", packs: " + ids));
        }
    }

    @Override
    public CompletableFuture<Object> shutdown() {
        shutdown = true;
        return CompletableFuture.completedFuture(null);
    }

    @Override
    public void exit() {
        exit.accept(shutdown ? 0 : 1);
    }

    @Override
    public TextDocumentService getTextDocumentService() {
        return documents;
    }

    @Override
    public WorkspaceService getWorkspaceService() {
        return workspace;
    }
}
