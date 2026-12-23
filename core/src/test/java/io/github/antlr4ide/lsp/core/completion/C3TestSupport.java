package io.github.antlr4ide.lsp.core.completion;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

/** Helpers shared by the tests ported from antlr4-c3. */
final class C3TestSupport {

  private C3TestSupport() {}

  static final class CountingErrorListener extends BaseErrorListener {
    int errorCount;

    @Override
    public void syntaxError(
        Recognizer<?, ?> recognizer,
        Object offendingSymbol,
        int line,
        int column,
        String msg,
        RecognitionException e) {
      errorCount++;
    }
  }

  /** A parser over the given input, with its error listener replaced by a counting one. */
  static <P extends Parser> P parser(
      String input,
      Function<org.antlr.v4.runtime.CharStream, Lexer> lexer,
      Function<CommonTokenStream, P> parser,
      CountingErrorListener errors) {
    var tokens = new CommonTokenStream(lexer.apply(CharStreams.fromString(input)));
    P p = parser.apply(tokens);
    p.removeErrorListeners();
    p.addErrorListener(errors);
    return p;
  }

  static List<Integer> list(int... values) {
    var result = new ArrayList<Integer>();
    for (int v : values) {
      result.add(v);
    }
    return result;
  }
}
