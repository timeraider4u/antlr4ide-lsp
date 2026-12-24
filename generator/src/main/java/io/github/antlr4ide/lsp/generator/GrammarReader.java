package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.antlr.v4.Tool;
import org.antlr.v4.parse.ANTLRParser;
import org.antlr.v4.tool.Grammar;
import org.antlr.v4.tool.ast.ActionAST;
import org.antlr.v4.tool.ast.GrammarAST;
import org.antlr.v4.tool.ast.GrammarRootAST;

/**
 * Reads {@code .g4} files with the ANTLR tool's {@link Grammar} API. No parser code is generated or
 * compiled: rules, tokens and literals come straight from the grammar.
 */
public final class GrammarReader {

  private static final Pattern PACKAGE = Pattern.compile("package\\s+([\\w.]+)\\s*;");

  /**
   * Reads one language's grammars: a combined grammar, or a parser grammar and its lexer grammar.
   *
   * @throws GeneratorException if a grammar has errors or the files do not make one language
   */
  public GrammarModel read(List<Path> grammarFiles) {
    if (grammarFiles.isEmpty()) {
      throw new GeneratorException("no grammar files given");
    }
    Path vocabulary = createTempDirectory();
    try {
      return read(grammarFiles, vocabulary);
    } finally {
      deleteTree(vocabulary);
    }
  }

  private static GrammarModel read(List<Path> grammarFiles, Path vocabulary) {
    var tool = new Tool(new String[] {"-lib", vocabulary.toString()});
    var messages = new ToolMessages(tool);
    tool.addListener(messages);
    var grammars = new ArrayList<Grammar>();
    for (Path file : grammarFiles) {
      if (!Files.isRegularFile(file)) {
        throw new GeneratorException(file + ": no such grammar file");
      }
      GrammarRootAST ast = tool.parseGrammar(file.toString());
      if (ast != null) {
        Grammar grammar = tool.createGrammar(ast);
        grammar.fileName = file.toString();
        grammars.add(grammar);
      }
    }
    messages.failOnErrors();
    // A grammar that another one imports is read as part of it, not as a language of its own.
    Set<String> imported = imported(grammars);
    grammars.removeIf(g -> imported.contains(g.name));
    // Lexers first: a parser grammar's tokenVocab reads the .tokens file each one leaves behind.
    grammars.sort(Comparator.comparing(g -> !g.isLexer()));
    for (Grammar grammar : grammars) {
      tool.process(grammar, false);
      messages.failOnErrors();
      if (grammar.isLexer()) {
        writeTokensFile(grammar, vocabulary);
      }
    }
    return model(grammars, messages.warnings());
  }

  private static Set<String> imported(List<Grammar> grammars) {
    var names = new HashSet<String>();
    for (Grammar grammar : grammars) {
      GrammarAST imports = (GrammarAST) grammar.ast.getFirstChildWithType(ANTLRParser.IMPORT);
      if (imports == null) {
        continue;
      }
      for (int i = 0; i < imports.getChildCount(); i++) {
        // import A; names A, and import B = A; names A as well.
        GrammarAST child = (GrammarAST) imports.getChild(i);
        GrammarAST name = child.getChildCount() > 1 ? (GrammarAST) child.getChild(1) : child;
        names.add(name.getText());
      }
    }
    return names;
  }

  private static GrammarModel model(List<Grammar> grammars, List<String> warnings) {
    List<Grammar> parsers = grammars.stream().filter(g -> !g.isLexer()).toList();
    if (parsers.size() != 1) {
      throw new GeneratorException(
          "expected one parser or combined grammar, found " + parsers.size());
    }
    Grammar parser = parsers.get(0);
    List<Grammar> lexers = grammars.stream().filter(Grammar::isLexer).toList();
    String name = languageName(parser.name);
    String lexerClass = lexerClass(parser, lexers);
    List<TokenInfo> tokens = tokens(parser);
    return new GrammarModel(
        name,
        Path.of(parser.fileName),
        parser.getRecognizerName(),
        lexerClass,
        headerPackage(grammars),
        GrammarRules.of(parser),
        tokens,
        warnings,
        editorHints(parser, lexers, lexerClass, tokens));
  }

  private static EditorHints editorHints(
      Grammar parser, List<Grammar> lexers, String lexerClass, List<TokenInfo> tokens) {
    if (parser.implicitLexer != null) {
      return EditorHints.of(parser.implicitLexer, tokens);
    }
    return lexers.stream()
        .filter(lexer -> lexer.name.equals(lexerClass))
        .findFirst()
        .map(lexer -> EditorHints.of(lexer, tokens))
        .orElse(EditorHints.NONE);
  }

  /**
   * {@code DotconfigParser} is the language {@code Dotconfig}; a combined grammar keeps its name.
   */
  static String languageName(String grammarName) {
    String suffix = "Parser";
    if (grammarName.endsWith(suffix) && grammarName.length() > suffix.length()) {
      return grammarName.substring(0, grammarName.length() - suffix.length());
    }
    return grammarName;
  }

  private static String lexerClass(Grammar parser, List<Grammar> lexers) {
    if (parser.implicitLexer != null) {
      return parser.implicitLexer.getRecognizerName();
    }
    String vocab = parser.getOptionString("tokenVocab");
    if (vocab != null) {
      return vocab;
    }
    if (lexers.size() == 1) {
      return lexers.get(0).name;
    }
    throw new GeneratorException(
        parser.fileName + ": a parser grammar needs a tokenVocab option or one lexer grammar");
  }

  private static String headerPackage(List<Grammar> grammars) {
    for (Grammar grammar : grammars) {
      ActionAST header = grammar.namedActions.get("header");
      if (header != null) {
        Matcher matcher = PACKAGE.matcher(header.getText());
        if (matcher.find()) {
          return matcher.group(1);
        }
      }
    }
    return null;
  }

  private static List<TokenInfo> tokens(Grammar grammar) {
    return grammar.tokenNameToTypeMap.entrySet().stream()
        .filter(e -> e.getValue() > 0)
        .sorted(Map.Entry.comparingByValue())
        .map(e -> new TokenInfo(e.getKey(), e.getValue(), literal(grammar, e.getValue())))
        .toList();
  }

  private static String literal(Grammar grammar, int type) {
    List<String> literals = grammar.typeToStringLiteralList;
    return type < literals.size() ? literals.get(type) : null;
  }

  /** The {@code .tokens} file ANTLR would write, so that parser grammars find the lexer's types. */
  private static void writeTokensFile(Grammar lexer, Path folder) {
    var text = new StringBuilder();
    lexer.tokenNameToTypeMap.forEach((name, type) -> {
      if (type > 0) {
        text.append(name).append('=').append(type).append('\n');
      }
    });
    lexer.stringLiteralToTypeMap.forEach(
        (literal, type) -> text.append(literal).append('=').append(type).append('\n'));
    try {
      Files.writeString(folder.resolve(lexer.name + ".tokens"), text);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static Path createTempDirectory() {
    try {
      return Files.createTempDirectory("antlr4ide-generator");
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void deleteTree(Path folder) {
    try (Stream<Path> paths = Files.walk(folder)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.delete(path);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
