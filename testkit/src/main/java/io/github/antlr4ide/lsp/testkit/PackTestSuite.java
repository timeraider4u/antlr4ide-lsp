package io.github.antlr4ide.lsp.testkit;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.eclipse.lsp4j.DidCloseTextDocumentParams;
import org.eclipse.lsp4j.DidOpenTextDocumentParams;
import org.eclipse.lsp4j.MessageActionItem;
import org.eclipse.lsp4j.MessageParams;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.ShowMessageRequestParams;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.TextDocumentItem;
import org.eclipse.lsp4j.services.LanguageClient;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import io.github.antlr4ide.lsp.core.Antlr4ideLanguageServer;
import io.github.antlr4ide.lsp.core.DocumentParser;
import io.github.antlr4ide.lsp.core.PackRegistry;
import io.github.antlr4ide.lsp.pack.LanguagePack;

/**
 * Runs a pack's test suites. Extend it once per pack:
 *
 * <pre>
 * class DotconfigPackTest extends PackTestSuite {
 *     &#64;Override
 *     protected LanguagePack pack() {
 *         return new DotconfigPack();
 *     }
 * }
 * </pre>
 *
 * <p>Suites live in {@code src/test/suites/<suite>/valid/} and {@code src/test/suites/<suite>/invalid/},
 * one example file per test. A valid file must parse without errors. An invalid file must produce
 * errors; if an expected-errors file such as {@code foo.config.errors.json} lies next to it, the
 * errors must match it in order (see {@link ExpectedError}).
 *
 * <p>Every file is tested at two levels: by the parser alone, and through the core server, which
 * checks the diagnostics an editor receives.
 */
public abstract class PackTestSuite {

    private static final String LANGUAGE_ID = "plaintext";
    private static final Comparator<ReportedError> BY_POSITION =
            Comparator.comparingInt(ReportedError::line).thenComparingInt(ReportedError::column);

    /** The pack under test. */
    protected abstract LanguagePack pack();

    /** The folder that holds the suites. Relative paths start at the module folder. */
    protected Path suitesRoot() {
        return Path.of("src", "test", "suites");
    }

    /** How long the server level waits for diagnostics. */
    protected long diagnosticsTimeoutSeconds() {
        return 10;
    }

    @TestFactory
    Stream<DynamicNode> parser() {
        LanguagePack pack = pack();
        return suites(file -> {
            String text = read(file.path());
            var errors = DocumentParser.parse(pack, text).errors().stream()
                    .map(e -> new ReportedError(e.line(), e.column() + 1, e.message()))
                    .sorted(BY_POSITION)
                    .toList();
            file.check(errors);
        });
    }

    @TestFactory
    Stream<DynamicNode> server() {
        LanguagePack pack = pack();
        return suites(file -> file.check(diagnosticsFromServer(pack, file.path())));
    }

    private List<ReportedError> diagnosticsFromServer(LanguagePack pack, Path path) throws Exception {
        var received = new CompletableFuture<PublishDiagnosticsParams>();
        var server = new Antlr4ideLanguageServer(PackRegistry.single(pack), code -> {});
        server.connect(new DiagnosticsClient(received));
        String uri = path.toAbsolutePath().toUri().toString();
        var docs = server.getTextDocumentService();
        docs.didOpen(new DidOpenTextDocumentParams(new TextDocumentItem(uri, LANGUAGE_ID, 1, read(path))));
        PublishDiagnosticsParams params = received.get(diagnosticsTimeoutSeconds(), TimeUnit.SECONDS);
        docs.didClose(new DidCloseTextDocumentParams(new TextDocumentIdentifier(uri)));
        return params.getDiagnostics().stream()
                .map(d -> new ReportedError(d.getRange().getStart().getLine() + 1,
                        d.getRange().getStart().getCharacter() + 1, d.getMessage().getLeft()))
                .sorted(BY_POSITION)
                .toList();
    }

    @FunctionalInterface
    private interface Check {
        void run(ExampleFile file) throws Exception;
    }

    private Stream<DynamicNode> suites(Check check) {
        Path root = suitesRoot();
        if (!Files.isDirectory(root)) {
            return Stream.of(DynamicTest.dynamicTest("suites folder exists", () -> {
                throw new AssertionError("No suites folder at " + root.toAbsolutePath());
            }));
        }
        return list(root).filter(Files::isDirectory).map(suite -> DynamicContainer.dynamicContainer(
                suite.getFileName().toString(), suite.toUri(),
                Stream.of(group(suite, true, check), group(suite, false, check)).flatMap(Stream::ofNullable)));
    }

    private static DynamicNode group(Path suite, boolean valid, Check check) {
        Path dir = suite.resolve(valid ? "valid" : "invalid");
        if (!Files.isDirectory(dir)) {
            return null;
        }
        var tests = list(dir)
                .filter(Files::isRegularFile)
                .filter(p -> !p.getFileName().toString().endsWith(ExpectedError.SUFFIX))
                .map(p -> DynamicTest.dynamicTest(p.getFileName().toString(), p.toUri(),
                        () -> check.run(new ExampleFile(p, valid))));
        return DynamicContainer.dynamicContainer(dir.getFileName().toString(), dir.toUri(), tests);
    }

    private static Stream<Path> list(Path dir) {
        try (var entries = Files.list(dir)) {
            return new ArrayList<>(entries.sorted().toList()).stream();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private record DiagnosticsClient(CompletableFuture<PublishDiagnosticsParams> received) implements LanguageClient {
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
