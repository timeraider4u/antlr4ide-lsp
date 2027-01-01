package io.github.antlr4ide.lsp.gradle;

import org.gradle.api.logging.Logger;
import org.gradle.api.logging.Logging;
import org.gradle.api.tasks.testing.TestDescriptor;
import org.gradle.api.tasks.testing.TestOutputEvent;
import org.gradle.api.tasks.testing.TestOutputListener;

/**
 * Shows the testkit's count of test examples per pack in the build's output. The testkit prints it,
 * and Gradle would otherwise keep everything the tests print to itself.
 */
final class ExampleCounts implements TestOutputListener {

  /** What starts the testkit's line; the rest of the line is shown. */
  static final String PREFIX = "antlr4ide: ";

  private final Logger logger;

  ExampleCounts() {
    this(Logging.getLogger(ExampleCounts.class));
  }

  ExampleCounts(Logger logger) {
    this.logger = logger;
  }

  @Override
  public void onOutput(TestDescriptor test, TestOutputEvent event) {
    if (event.getDestination() != TestOutputEvent.Destination.StdOut) {
      return;
    }
    for (String line : event.getMessage().lines().toList()) {
      if (line.startsWith(PREFIX)) {
        logger.lifecycle(line.substring(PREFIX.length()));
      }
    }
  }
}
