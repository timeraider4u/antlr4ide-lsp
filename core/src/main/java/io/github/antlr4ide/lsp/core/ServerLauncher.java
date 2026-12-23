package io.github.antlr4ide.lsp.core;

import java.io.InputStream;
import java.io.PrintStream;
import java.util.concurrent.ExecutionException;

import org.eclipse.lsp4j.launch.LSPLauncher;

/** Starts the server on standard input and output, with every pack on the class path. */
public final class ServerLauncher {

    private ServerLauncher() {}

    public static void main(String[] args) throws InterruptedException {
        InputStream in = System.in;
        PrintStream out = System.out;
        // Standard output carries the protocol. Anything else printed there would corrupt it.
        System.setOut(System.err);

        var server = new Antlr4ideLanguageServer(PackRegistry.fromClassPath(), System::exit);
        var launcher = LSPLauncher.createServerLauncher(server, in, out);
        server.connect(launcher.getRemoteProxy());
        try {
            launcher.startListening().get();
        } catch (ExecutionException e) {
            System.err.println(Antlr4ideLanguageServer.NAME + ": connection failed: " + e.getCause());
            System.exit(1);
        }
        // The client closed the connection without sending exit.
        System.exit(1);
    }
}
