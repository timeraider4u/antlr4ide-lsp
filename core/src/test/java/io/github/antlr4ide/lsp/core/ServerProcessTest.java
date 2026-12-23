package io.github.antlr4ide.lsp.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.eclipse.lsp4j.ClientCapabilities;
import org.eclipse.lsp4j.InitializeParams;
import org.eclipse.lsp4j.InitializedParams;
import org.eclipse.lsp4j.launch.LSPLauncher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Starts the server the way an editor does: a separate Java process speaking over stdio. */
class ServerProcessTest {

  @Test
  @Timeout(60)
  void editorConnectsInitializesAndShutsDown() throws Exception {
    String java = ProcessHandle.current().info().command().orElse("java");
    Path dist = Path.of(System.getProperty("antlr4ide.serverDist"));
    var command = new ArrayList<String>();
    command.add(java);
    // The JaCoCo agent, when the build measures coverage.
    String jvmArgs = System.getProperty("antlr4ide.serverJvmArgs");
    if (jvmArgs != null) {
      command.add(jvmArgs);
    }
    command.addAll(List.of("-cp", dist + File.separator + "*", ServerLauncher.class.getName()));
    var process =
        new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.INHERIT).start();
    try {
      var client = new TestClient();
      var launcher =
          LSPLauncher.createClientLauncher(
              client, process.getInputStream(), process.getOutputStream());
      var listening = launcher.startListening();
      var server = launcher.getRemoteProxy();

      var params = new InitializeParams();
      params.setProcessId((int) ProcessHandle.current().pid());
      params.setCapabilities(new ClientCapabilities());
      var result = server.initialize(params).get(30, TimeUnit.SECONDS);
      assertEquals(Antlr4ideLanguageServer.NAME, result.getServerInfo().getName());

      server.initialized(new InitializedParams());
      server.shutdown().get(10, TimeUnit.SECONDS);
      server.exit();

      assertTrue(process.waitFor(10, TimeUnit.SECONDS), "server did not exit");
      assertEquals(0, process.exitValue());
      // The connection ends when the server closes its output.
      listening.get(10, TimeUnit.SECONDS);
      assertTrue(
          client.logs.stream()
              .anyMatch(m -> m.getMessage().startsWith(Antlr4ideLanguageServer.NAME)));
    } finally {
      process.destroyForcibly();
    }
  }
}
