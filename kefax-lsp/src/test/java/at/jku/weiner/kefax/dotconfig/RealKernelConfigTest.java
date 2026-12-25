package at.jku.weiner.kefax.dotconfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.antlr4ide.lsp.core.DocumentParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Parses the kernel configurations installed on this machine, such as /boot/config-6.8.0-31-generic
 * on Ubuntu. They are thousands of lines of real kconfig output, without copying any into the
 * repository. Skipped where none exist.
 */
class RealKernelConfigTest {

  @TestFactory
  Stream<DynamicTest> installedKernelConfigsParseWithoutErrors() throws IOException {
    Path boot = Path.of("/boot");
    List<Path> configs = List.of();
    if (Files.isDirectory(boot)) {
      try (var files = Files.list(boot)) {
        configs =
            files
                .filter(p -> p.getFileName().toString().startsWith("config-"))
                .filter(Files::isReadable)
                .sorted()
                .toList();
      }
    }
    assumeTrue(!configs.isEmpty(), "no /boot/config-* on this machine");
    var pack = new DotconfigPack();
    return configs.stream()
        .map(path ->
            DynamicTest.dynamicTest(
                path.toString(),
                () -> {
                  var result = DocumentParser.parse(pack, Files.readString(path));
                  assertEquals(List.of(), result.errors());
                }));
  }
}
