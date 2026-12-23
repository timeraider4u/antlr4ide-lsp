package io.github.antlr4ide.lsp.testkit;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import org.opentest4j.AssertionFailedError;

/** One example file of a suite, and the rules it must follow. */
record ExampleFile(Path path, boolean valid) {

    Path expectedErrorsFile() {
        return path.resolveSibling(path.getFileName() + ExpectedError.SUFFIX);
    }

    /** Fails unless the reported errors follow the rules for this file. */
    void check(List<ReportedError> actual) throws Exception {
        if (valid) {
            if (!actual.isEmpty()) {
                fail("A valid file must parse without errors, but got:", actual);
            }
            return;
        }
        if (actual.isEmpty()) {
            throw new AssertionFailedError(path + ": an invalid file must produce errors, but got none");
        }
        Path expectedFile = expectedErrorsFile();
        if (!Files.exists(expectedFile)) {
            return;
        }
        List<ExpectedError> expected = ExpectedError.read(expectedFile);
        boolean ok = expected.size() == actual.size();
        for (int i = 0; ok && i < expected.size(); i++) {
            ok = expected.get(i).matches(actual.get(i));
        }
        if (!ok) {
            throw new AssertionFailedError(path + ": errors do not match " + expectedFile.getFileName()
                    + "\nexpected:\n" + lines(expected) + "\nbut got:\n" + lines(actual),
                    lines(expected), lines(actual));
        }
    }

    private void fail(String what, List<ReportedError> actual) {
        throw new AssertionFailedError(path + ": " + what + "\n" + lines(actual));
    }

    private static String lines(List<?> items) {
        return items.stream().map(i -> "  " + i).collect(Collectors.joining("\n"));
    }
}
