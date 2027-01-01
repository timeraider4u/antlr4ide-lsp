package io.github.antlr4ide.lsp.generator;

import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What the generator assumes where nobody wrote anything. Highlights are guessed on every run, so
 * tokens added to the grammar later are covered while the pack has no highlighting file of its own;
 * the rest only fills in the config file that the first build writes.
 */
final class Guesses {

  private static final Pattern WORD = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
  private static final Pattern SYMBOLS = Pattern.compile("[^A-Za-z0-9_\\s]+");
  private static final Set<String> PUNCTUATION =
      Set.of("(", ")", "[", "]", "{", "}", ",", ";", ".");
  private static final Pattern NAME_PARTS = Pattern.compile("_|(?<=[a-z0-9])(?=[A-Z])");

  private Guesses() {}

  /** The language name in lower case, with anything but letters and digits as '-'. */
  static String id(GrammarModel model) {
    String id = model.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
    id = id.replaceAll("^[^a-z]+|-+$", "");
    return id.isEmpty() ? "language" : id;
  }

  static List<String> filePatterns(GrammarModel model) {
    return List.of("*." + model.name().toLowerCase(Locale.ROOT));
  }

  /** The rule that ends in EOF; else the first one no other rule uses; else the first one. */
  static Optional<String> startRule(GrammarModel model) {
    Optional<ParserRule> withEof = model.rules().stream().filter(ParserRule::usesEof).findFirst();
    if (withEof.isPresent()) {
      return withEof.map(ParserRule::name);
    }
    Set<String> used =
        model.rules().stream()
            .flatMap(rule -> rule.ruleRefs().stream())
            .collect(Collectors.toUnmodifiableSet());
    return model.rules().stream()
        .map(ParserRule::name)
        .filter(name -> !used.contains(name))
        .findFirst()
        .or(() -> model.rules().stream().map(ParserRule::name).findFirst());
  }

  /** Every token that a guess highlights, in token type order. */
  static Map<TokenInfo, Highlight> highlights(GrammarModel model) {
    var highlights = new LinkedHashMap<TokenInfo, Highlight>();
    for (TokenInfo token : model.tokens()) {
      highlight(token).ifPresent(h -> highlights.put(token, h));
    }
    return highlights;
  }

  /**
   * A literal decides first: a word is a keyword, symbols are an operator, brackets and separators
   * stay plain. Without a literal, the name decides: {@code COMMENT}, {@code STRING}, {@code
   * INT}/{@code NUMBER}/{@code HEX}/{@code FLOAT} and {@code ID}/{@code NAME}/{@code IDENT} as a
   * part of it, such as {@code LINE_COMMENT} or {@code StringLiteral}.
   */
  static Optional<Highlight> highlight(TokenInfo token) {
    String literal = token.literalText();
    if (literal != null) {
      return literalHighlight(literal);
    }
    Set<String> parts = nameParts(token.name());
    if (parts.contains("COMMENT")) {
      return Optional.of(Highlight.COMMENT);
    }
    if (parts.contains("STRING")) {
      return Optional.of(Highlight.STRING);
    }
    if (containsAny(parts, "INT", "INTEGER", "NUMBER", "HEX", "FLOAT")) {
      return Optional.of(Highlight.NUMBER);
    }
    if (isNameLike(parts)) {
      return Optional.of(Highlight.NAME);
    }
    return Optional.empty();
  }

  private static Optional<Highlight> literalHighlight(String literal) {
    if (WORD.matcher(literal).matches()) {
      return Optional.of(Highlight.KEYWORD);
    }
    if (PUNCTUATION.contains(literal) || !SYMBOLS.matcher(literal).matches()) {
      return Optional.empty();
    }
    return Optional.of(Highlight.OPERATOR);
  }

  /** Whether a token's name says it holds a name, such as {@code ID} or {@code Identifier}. */
  static boolean isNameLike(String tokenName) {
    return isNameLike(nameParts(tokenName));
  }

  private static boolean isNameLike(Set<String> parts) {
    return containsAny(parts, "ID", "IDENT", "IDENTIFIER", "NAME");
  }

  /** {@code LINE_COMMENT} and {@code LineComment} both give LINE and COMMENT. */
  static Set<String> nameParts(String name) {
    return Arrays.stream(NAME_PARTS.split(name))
        .filter(part -> !part.isEmpty())
        .map(part -> part.toUpperCase(Locale.ROOT))
        .collect(Collectors.toUnmodifiableSet());
  }

  private static boolean containsAny(Set<String> parts, String... names) {
    return Arrays.stream(names).anyMatch(parts::contains);
  }
}
