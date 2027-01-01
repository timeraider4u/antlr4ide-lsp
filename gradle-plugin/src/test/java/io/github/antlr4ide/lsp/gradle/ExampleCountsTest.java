package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.gradle.api.logging.Logger;
import org.gradle.api.tasks.testing.TestOutputEvent;
import org.junit.jupiter.api.Test;

class ExampleCountsTest {

  private final List<String> logged = new ArrayList<>();

  /** A logger that records what is logged at lifecycle level. */
  private final Logger logger =
      (Logger)
          Proxy.newProxyInstance(
              Logger.class.getClassLoader(),
              new Class<?>[] {Logger.class},
              (proxy, method, args) -> {
                if (method.getName().equals("lifecycle") && args.length == 1) {
                  logged.add((String) args[0]);
                }
                return null;
              });

  private static TestOutputEvent event(TestOutputEvent.Destination destination, String message) {
    return new TestOutputEvent() {
      @Override
      public Destination getDestination() {
        return destination;
      }

      @Override
      public String getMessage() {
        return message;
      }

      @Override
      public long getLogTime() {
        return 0;
      }
    };
  }

  @Test
  void showsOnlyTheTestkitsLines() {
    var counts = new ExampleCounts(logger);
    counts.onOutput(
        null,
        event(
            TestOutputEvent.Destination.StdOut,
            "antlr4ide: 15 test examples for dotconfig\nother output\r\n"));
    counts.onOutput(null, event(TestOutputEvent.Destination.StdErr, "antlr4ide: not this\n"));
    assertEquals(List.of("15 test examples for dotconfig"), logged);
  }

  @Test
  void logsToGradlesOwnLogger() {
    var counts = new ExampleCounts();
    counts.onOutput(null, event(TestOutputEvent.Destination.StdOut, "nothing to show\n"));
  }
}
