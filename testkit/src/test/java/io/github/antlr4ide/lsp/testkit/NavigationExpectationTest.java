package io.github.antlr4ide.lsp.testkit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NavigationExpectationTest {

    @TempDir
    Path dir;

    private List<NavigationExpectation> read(String json) throws IOException {
        Path file = dir.resolve("x.navigation.json");
        Files.writeString(file, json);
        return NavigationExpectation.read(file);
    }

    @Test
    void readsAndSortsPositions() throws IOException {
        var e = read("[ { \"definition\": [\"10:2\"], \"references\": [\"10:2\", \"2:30\", \"10:1\"] }, "
                + "{ \"definition\": [] } ]");
        assertEquals(List.of("10:2"), e.get(0).definition());
        assertEquals(List.of("2:30", "10:1", "10:2"), e.get(0).references());
        assertEquals(List.of(), e.get(1).definition());
        assertNull(e.get(1).references());
    }

    @Test
    void refusesMistakes() {
        assertThrows(IOException.class, () -> read("{}"));
        assertThrows(IOException.class, () -> read("[ {} ]"));
        assertThrows(IOException.class, () -> read("[ { \"definitions\": [] } ]"));
        assertThrows(IOException.class, () -> read("[ { \"definition\": [\"3\"] } ]"));
        assertThrows(IOException.class, () -> read("[ not json"));
    }
}
