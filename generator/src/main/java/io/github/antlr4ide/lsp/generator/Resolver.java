package io.github.antlr4ide.lsp.generator;

import io.github.antlr4ide.lsp.generator.PackConfig.DefinitionConfig;
import io.github.antlr4ide.lsp.generator.PackConfig.ReferenceConfig;
import io.github.antlr4ide.lsp.generator.ResolvedPack.DefinitionSpec;
import io.github.antlr4ide.lsp.generator.ResolvedPack.ReferenceSpec;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/**
 * Checks a config file against the grammar and fills in the guessed highlights, and the guessed
 * definitions and references where the file says {@code null} for them. Every problem is reported
 * at once: a name the grammar lacks, an unknown kind or highlight, a reference to a kind that no
 * definition has.
 */
public final class Resolver {

  private static final Pattern ID = Pattern.compile("[a-z][a-z0-9-]*");

  private final GrammarModel model;
  private final String source;
  private final List<String> problems = new ArrayList<>();

  private Resolver(GrammarModel model, String source) {
    this.model = model;
    this.source = source;
  }

  /**
   * Checks the config against the grammar and fills in the guesses.
   *
   * @param source the config file's name, for messages
   * @throws GeneratorException listing every problem
   */
  public static ResolvedPack resolve(GrammarModel model, PackConfig config, String source) {
    return new Resolver(model, source).resolve(config);
  }

  private ResolvedPack resolve(PackConfig config) {
    checkId(config.id());
    checkFilePatterns(config.filePatterns());
    checkStartRule(config.startRule());
    for (String trigger : config.completionTriggerCharacters()) {
      if (trigger.isEmpty()) {
        problem("completionTriggerCharacters", "must not hold an empty string");
      }
    }
    Map<TokenInfo, Highlight> highlights = highlights(config.highlights());
    boolean definitionsGuessed = config.definitions() == null;
    List<DefinitionSpec> definitions =
        definitionsGuessed ? Suggestions.definitions(model) : definitions(config.definitions());
    boolean referencesGuessed = config.references() == null;
    List<ReferenceSpec> references =
        referencesGuessed
            ? Suggestions.references(model)
            : references(config.references(), definitions);
    if (!problems.isEmpty()) {
      throw new GeneratorException(problems);
    }
    return new ResolvedPack(
        config.id(),
        config.filePatterns(),
        config.startRule(),
        config.completionTriggerCharacters(),
        highlights,
        definitions,
        references,
        definitionsGuessed,
        referencesGuessed);
  }

  private void checkId(String id) {
    if (id == null) {
      problem("id", "missing; for example \"" + Guesses.id(model) + "\"");
    } else if (!ID.matcher(id).matches()) {
      problem("id", "must be lower case letters, digits and '-', starting with a letter");
    }
  }

  private void checkFilePatterns(List<String> patterns) {
    if (patterns == null || patterns.isEmpty()) {
      problem(
          "filePatterns", "missing; for example [\"" + Guesses.filePatterns(model).get(0) + "\"]");
    } else if (patterns.stream().anyMatch(String::isBlank)) {
      problem("filePatterns", "must not hold an empty pattern");
    }
  }

  private void checkStartRule(String startRule) {
    if (startRule == null) {
      String example = Guesses.startRule(model).orElse("file");
      problem("startRule", "missing; for example \"" + example + "\"");
    } else {
      checkRule("startRule", startRule);
    }
  }

  private Map<TokenInfo, Highlight> highlights(Map<String, String> overrides) {
    // A token mapped to null has its guess switched off with "none".
    var chosen = new LinkedHashMap<TokenInfo, Highlight>();
    overrides.forEach((key, value) -> {
      Optional<TokenInfo> token = model.token(key);
      if (token.isEmpty()) {
        problem("highlights." + key, "no such token in the grammar");
      } else if (value.equals(PackConfig.NO_HIGHLIGHT)) {
        chosen.put(token.get(), null);
      } else {
        highlightValue("highlights." + key, value).ifPresent(h -> chosen.put(token.get(), h));
      }
    });
    var highlights = new LinkedHashMap<TokenInfo, Highlight>();
    for (TokenInfo token : model.tokens()) {
      Highlight highlight =
          chosen.containsKey(token) ? chosen.get(token) : Guesses.highlight(token).orElse(null);
      if (highlight != null) {
        highlights.put(token, highlight);
      }
    }
    return highlights;
  }

  private Optional<Highlight> highlightValue(String path, String value) {
    Optional<Highlight> highlight = enumValue(Highlight.class, value);
    if (highlight.isEmpty()) {
      problem(
          path,
          "unknown highlight \""
              + value
              + "\"; expected one of "
              + choices(Highlight.values())
              + " or "
              + PackConfig.NO_HIGHLIGHT);
    }
    return highlight;
  }

  private List<DefinitionSpec> definitions(List<DefinitionConfig> configs) {
    var definitions = new ArrayList<DefinitionSpec>();
    for (int i = 0; i < configs.size(); i++) {
      DefinitionConfig config = configs.get(i);
      String path = "definitions[" + i + "].";
      checkRuleAndNames(path, config.rule(), config.names());
      checkPattern(path + "namePattern", config.namePattern());
      Optional<DefinitionKind> kind = kind(path + "kind", config.kind());
      kind.ifPresent(k ->
          definitions.add(
              new DefinitionSpec(
                  config.rule(), config.names(), k, config.namePattern(), config.each())));
    }
    return definitions;
  }

  private List<ReferenceSpec> references(
      List<ReferenceConfig> configs, List<DefinitionSpec> definitions) {
    Set<DefinitionKind> defined =
        definitions.stream().map(DefinitionSpec::kind).collect(Collectors.toUnmodifiableSet());
    var references = new ArrayList<ReferenceSpec>();
    for (int i = 0; i < configs.size(); i++) {
      ReferenceConfig config = configs.get(i);
      String path = "references[" + i + "].";
      checkRuleAndNames(path, config.rule(), config.names());
      var kinds = new ArrayList<DefinitionKind>();
      for (String value : config.to()) {
        Optional<DefinitionKind> kind = kind(path + "to", value);
        if (kind.isPresent() && kinds.contains(kind.get())) {
          problem(path + "to", "\"" + value + "\" is listed twice");
          continue;
        }
        kind.ifPresent(kinds::add);
        if (kind.isPresent() && !defined.contains(kind.get())) {
          problem(path + "to", "no definition has the kind \"" + value + "\"");
        }
      }
      references.add(new ReferenceSpec(config.rule(), config.names(), config.each(), kinds));
    }
    return references;
  }

  private void checkRuleAndNames(String path, String rule, List<String> names) {
    if (rule == null) {
      problem(path + "rule", "missing");
    } else {
      checkRule(path + "rule", rule);
    }
    if (names.isEmpty()) {
      problem(path + "name", "missing: the token that holds the name, such as \"ID\"");
    }
    for (String name : names.stream().distinct().toList()) {
      if (names.indexOf(name) != names.lastIndexOf(name)) {
        problem(path + "name", name + " is listed twice");
      }
      if (model.tokens().stream().noneMatch(t -> t.name().equals(name))) {
        problem(path + "name", "no token " + name + " in the grammar");
      }
    }
  }

  private void checkRule(String path, String rule) {
    if (model.rule(rule).isEmpty()) {
      problem(path, "no parser rule " + rule + " in the grammar");
    }
  }

  private void checkPattern(String path, String pattern) {
    if (pattern == null) {
      return;
    }
    try {
      Pattern.compile(pattern);
    } catch (PatternSyntaxException e) {
      problem(path, "not a valid regular expression: " + e.getDescription());
    }
  }

  private Optional<DefinitionKind> kind(String path, String value) {
    if (value == null) {
      problem(path, "missing; expected one of " + choices(DefinitionKind.values()));
      return Optional.empty();
    }
    Optional<DefinitionKind> kind = enumValue(DefinitionKind.class, value);
    if (kind.isEmpty()) {
      problem(
          path,
          "unknown kind \"" + value + "\"; expected one of " + choices(DefinitionKind.values()));
    }
    return kind;
  }

  /** Config files write enum values in lower case, such as {@code enum_member}. */
  static String configName(Enum<?> value) {
    return value.name().toLowerCase(Locale.ROOT);
  }

  private static <E extends Enum<E>> Optional<E> enumValue(Class<E> type, String value) {
    return Arrays.stream(type.getEnumConstants())
        .filter(e -> configName(e).equals(value))
        .findFirst();
  }

  private static String choices(Enum<?>[] values) {
    return Arrays.stream(values).map(Resolver::configName).collect(Collectors.joining(", "));
  }

  private void problem(String path, String message) {
    problems.add(source + ": " + path + ": " + message);
  }
}
