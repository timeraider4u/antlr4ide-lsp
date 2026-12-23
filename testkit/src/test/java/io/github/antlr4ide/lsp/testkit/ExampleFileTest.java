package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.opentest4j.AssertionFailedError;

/** The rules for valid and invalid files, including the failures the suites above never show. */
class ExampleFileTest {

    @TempDir
    Path dir;

    private final ReportedError error = new ReportedError(2, 5, "missing NUMBER at ';'");

    @Test
    void validFileWithErrorsFails() {
        var file = new ExampleFile(dir.resolve("a.sample"), true);
        assertThrows(AssertionFailedError.class, () -> file.check(List.of(error)));
        assertDoesNotThrow(() -> file.check(List.of()));
    }

    @Test
    void invalidFileWithoutErrorsFails() {
        var file = new ExampleFile(dir.resolve("a.sample"), false);
        assertThrows(AssertionFailedError.class, () -> file.check(List.of()));
        assertDoesNotThrow(() -> file.check(List.of(error)));
    }

    @Test
    void expectedErrorsMustMatchPositionAndMessagePart() throws Exception {
        var file = new ExampleFile(dir.resolve("a.sample"), false);
        Files.writeString(file.expectedErrorsFile(), "[{\"line\": 2, \"column\": 5, \"message\": \"NUMBER\"}]");
        assertDoesNotThrow(() -> file.check(List.of(error)));
        assertThrows(AssertionFailedError.class, () -> file.check(List.of(new ReportedError(2, 6, error.message()))));
        assertThrows(AssertionFailedError.class, () -> file.check(List.of(new ReportedError(2, 5, "other"))));
        assertThrows(AssertionFailedError.class, () -> file.check(List.of(error, error)));
    }

    @Test
    void messageIsOptional() throws Exception {
        var file = new ExampleFile(dir.resolve("a.sample"), false);
        Files.writeString(file.expectedErrorsFile(), "[{\"line\": 2, \"column\": 5}]");
        assertDoesNotThrow(() -> file.check(List.of(error)));
    }

    @Test
    void brokenExpectedErrorsFileIsReported() throws Exception {
        var file = new ExampleFile(dir.resolve("a.sample"), false);
        Files.writeString(file.expectedErrorsFile(), "[{\"line\": 2}]");
        assertThrows(java.io.IOException.class, () -> file.check(List.of(error)));
    }
}
