package io.github.antlr4ide.lsp.testkit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.antlr4ide.lsp.core.DocumentParser;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.Vocabulary;
import org.antlr.v4.runtime.tree.ErrorNode;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;

/**
 * The tokens and the parse tree of an example, in the formats of {@code .tokens.json} and {@code
 * .tree}. Both are read from the pack's lexer and parser directly, as the protocol has neither.
 *
 * <p>{@code foo.config.tokens.json}, one entry per token in input order, without EOF; lines and
 * columns are 1-based, and {@code channel} is there only for tokens off the default channel:
 *
 * <pre>
 * [
 *   {"type":"NAME","text":"CONFIG_FOO","line":1,"column":1},
 *   {"type":"COMMENT","text":"# a comment","line":2,"column":1,"channel":"HIDDEN"}
 * ]
 * </pre>
 *
 * <p>{@code foo.config.tree}, one node per line from the start rule, indented two spaces per level:
 * a rule shows its name, a token {@code TYPE 'text'}, without EOF. A token the parser could not
 * place starts with {@code error}. Tabs and line breaks in a token's text are written as {@code
 * \t}, {@code \r} and {@code \n}.
 */
final class ParseView {

  private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

  private ParseView() {}

  /** The tokens of a text, as the JSON array that {@code .tokens.json} holds. */
  static JsonArray tokens(LanguagePack pack, String text) {
    Lexer lexer = pack.createLexer(CharStreams.fromString(text));
    lexer.removeErrorListeners();
    Vocabulary vocabulary = lexer.getVocabulary();
    String[] channels = lexer.getChannelNames();
    var array = new JsonArray();
    for (Token token : lexer.getAllTokens()) {
      var entry = new JsonObject();
      entry.addProperty("type", typeName(vocabulary, token.getType()));
      entry.addProperty("text", token.getText());
      entry.addProperty("line", token.getLine());
      entry.addProperty("column", token.getCharPositionInLine() + 1);
      int channel = token.getChannel();
      if (channel != Token.DEFAULT_CHANNEL) {
        entry.addProperty("channel", channels[channel]);
      }
      array.add(entry);
    }
    return array;
  }

  /** The tokens as the text of a {@code .tokens.json} file: one entry per line. */
  static String tokensFile(JsonArray tokens) {
    if (tokens.isEmpty()) {
      return "[]\n";
    }
    var lines = new ArrayList<String>();
    tokens.forEach(t -> lines.add("  " + GSON.toJson(t)));
    return "[\n" + String.join(",\n", lines) + "\n]\n";
  }

  /** The parse tree of a text from the pack's start rule, one node per line. */
  static List<String> tree(LanguagePack pack, String text) {
    ParserRuleContext root = DocumentParser.parse(pack, text).tree();
    var lexer = pack.createLexer(CharStreams.fromString(""));
    String[] ruleNames = pack.createParser(new CommonTokenStream(lexer)).getRuleNames();
    var lines = new ArrayList<String>();
    tree(root, ruleNames, lexer.getVocabulary(), "", lines);
    return lines;
  }

  private static void tree(
      ParseTree node, String[] ruleNames, Vocabulary vocabulary, String indent, List<String> out) {
    if (node instanceof TerminalNode terminal) {
      Token token = terminal.getSymbol();
      if (token.getType() == Token.EOF) {
        return;
      }
      out.add(
          indent
              + (node instanceof ErrorNode ? "error " : "")
              + typeName(vocabulary, token.getType())
              + " '"
              + escape(token.getText())
              + "'");
      return;
    }
    var rule = (ParserRuleContext) node;
    out.add(indent + ruleNames[rule.getRuleIndex()]);
    for (int i = 0; i < rule.getChildCount(); i++) {
      tree(rule.getChild(i), ruleNames, vocabulary, indent + "  ", out);
    }
  }

  /** The token type's symbolic name, or its literal such as {@code '='} if it has no name. */
  static String typeName(Vocabulary vocabulary, int type) {
    String name = vocabulary.getSymbolicName(type);
    return name != null ? name : vocabulary.getLiteralName(type);
  }

  static String escape(String text) {
    return text.replace("\t", "\\t").replace("\r", "\\r").replace("\n", "\\n");
  }
}
