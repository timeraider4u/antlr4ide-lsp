package io.github.antlr4ide.lsp.core;

import io.github.antlr4ide.lsp.core.completion.CodeCompletionCore;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.Vocabulary;
import org.eclipse.lsp4j.CompletionItem;
import org.eclipse.lsp4j.CompletionItemKind;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextEdit;
import org.eclipse.lsp4j.jsonrpc.messages.Either;

/**
 * Completion at the caret: the grammar's fixed words, such as keywords, that may come next, and the
 * names defined in the document where a {@link Reference} rule may come next. Other tokens without
 * fixed text, such as numbers, are not offered.
 *
 * <p>The candidates come from {@link CodeCompletionCore}, through {@link CompletionWalk}. After a
 * syntax error the walk starts at the nearest rule around the caret, so one typo does not stop
 * completion in the rest of the file.
 */
public final class Completion {

  private Completion() {}

  public static List<CompletionItem> at(LanguagePack pack, String text, Position caret) {
    // Where syntax errors start, as code point indexes, to know where the walk can begin.
    var errorIndexes = new ArrayList<Integer>();
    var lexer = pack.createLexer(CharStreams.fromString(text));
    lexer.removeErrorListeners();
    lexer.addErrorListener(
        errorRecorder(errorIndexes, (r, symbol) -> ((Lexer) r)._tokenStartCharIndex));
    var tokens = new CommonTokenStream(lexer);
    tokens.fill();

    var word = CaretWord.find(tokens.getTokens(), new TextPositions(text), caret);
    if (word.isEmpty()) {
      return List.of();
    }
    var parser = pack.createParser(tokens);
    parser.removeErrorListeners();
    parser.addErrorListener(
        errorRecorder(
            errorIndexes,
            (r, symbol) -> symbol instanceof Token token ? token.getStartIndex() : null));
    ParserRuleContext tree = DocumentParser.invokeStartRule(pack, parser);

    Map<Integer, Reference> references =
        pack.references().stream()
            .collect(Collectors.toMap(Reference::ruleIndex, Function.identity(), (x, y) -> x));
    return CompletionWalk.run(
            parser, tree, tokens.getTokens(), word.get(), references.keySet(), errorIndexes)
        .map(walk -> {
          var items = new ArrayList<CompletionItem>();
          items.addAll(nameItems(pack, text, tree, references, walk, word.get(), caret));
          items.addAll(keywordItems(parser.getVocabulary(), walk, word.get(), caret));
          return List.copyOf(items);
        })
        .orElse(List.of());
  }

  private static List<CompletionItem> nameItems(
      LanguagePack pack,
      String text,
      ParserRuleContext tree,
      Map<Integer, Reference> references,
      CompletionWalk walk,
      CaretWord word,
      Position caret) {
    if (walk.referenceRules().isEmpty()) {
      return List.of();
    }
    var items = new ArrayList<CompletionItem>();
    var offered = new HashSet<String>();
    Symbols symbols = Symbols.of(pack, new ParseResult(tree, List.of()), text);
    for (int rule : walk.referenceRules()) {
      Reference reference = references.get(rule);
      for (Symbols.Occurrence definition : symbols.definitions()) {
        String name = definition.name();
        if (reference.nameTokenTypes().contains(definition.token().getType())
            && reference.accepts(definition.definition().kind())
            && name.startsWith(word.prefix())
            && offered.add(name)) {
          items.add(item(name, itemKind(definition.definition().kind()), word, caret));
        }
      }
    }
    return List.copyOf(items);
  }

  private static List<CompletionItem> keywordItems(
      Vocabulary vocabulary, CompletionWalk walk, CaretWord word, Position caret) {
    var items = new ArrayList<CompletionItem>();
    for (int type : walk.tokenTypes().stream().sorted().toList()) {
      String label = fixedText(vocabulary, type);
      // Words only: punctuation such as ':' or ';' is typed, not picked from a list.
      if (label != null
          && Character.isLetterOrDigit(label.codePointAt(0))
          && label.startsWith(word.prefix())) {
        items.add(item(label, CompletionItemKind.Keyword, word, caret));
      }
    }
    return List.copyOf(items);
  }

  private static CompletionItem item(
      String label, CompletionItemKind kind, CaretWord word, Position caret) {
    var item = new CompletionItem(label);
    item.setKind(kind);
    item.setTextEdit(Either.forLeft(new TextEdit(new Range(word.replaceStart(), caret), label)));
    return item;
  }

  static CompletionItemKind itemKind(DefinitionKind kind) {
    return switch (kind) {
      case VARIABLE -> CompletionItemKind.Variable;
      case CONSTANT -> CompletionItemKind.Constant;
      case FUNCTION -> CompletionItemKind.Function;
      case CLASS -> CompletionItemKind.Class;
      case MODULE -> CompletionItemKind.Module;
      case PROPERTY -> CompletionItemKind.Property;
      case FIELD -> CompletionItemKind.Field;
      case ENUM_MEMBER -> CompletionItemKind.EnumMember;
    };
  }

  /**
   * The fixed text of a token type, such as {@code y} for {@code Y : 'y';}, or null if it has none.
   */
  static String fixedText(Vocabulary vocabulary, int type) {
    String literal = vocabulary.getLiteralName(type);
    if (literal == null
        || literal.length() < 3
        || !literal.startsWith("'")
        || !literal.endsWith("'")) {
      return null;
    }
    return literal.substring(1, literal.length() - 1).replace("\\'", "'").replace("\\\\", "\\");
  }

  /** An error listener that records where errors start; {@code where} returns null to skip one. */
  private static BaseErrorListener errorRecorder(
      List<Integer> errorIndexes, BiFunction<Recognizer<?, ?>, Object, Integer> where) {
    return new BaseErrorListener() {
      @Override
      public void syntaxError(
          Recognizer<?, ?> recognizer,
          Object offendingSymbol,
          int line,
          int column,
          String msg,
          RecognitionException e) {
        Integer index = where.apply(recognizer, offendingSymbol);
        if (index != null) {
          errorIndexes.add(index);
        }
      }
    };
  }
}
