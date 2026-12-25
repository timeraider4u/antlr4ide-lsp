package io.github.antlr4ide.lsp.generator;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The config file as written, before it is checked against the grammar. Absent values are {@code
 * null} or empty; {@link Resolver} fills in guesses and reports what is wrong.
 *
 * @param id the pack's id
 * @param filePatterns the file names or globs the pack handles
 * @param startRule the parser rule that matches a whole file
 * @param completionTriggerCharacters characters after which completion opens by itself
 * @param highlights exceptions to the guessed highlighting: token name or literal to a highlight,
 *     or {@code none}
 * @param definitions the rules that define names, or {@code null} to use the guessed ones
 * @param references the rules that use names, or {@code null} to use the guessed ones
 * @param warnings what the file should say but does not, such as a missing {@code definitions}
 */
public record PackConfig(
    String id,
    List<String> filePatterns,
    String startRule,
    List<String> completionTriggerCharacters,
    Map<String, String> highlights,
    List<DefinitionConfig> definitions,
    List<ReferenceConfig> references,
    List<String> warnings) {

  /** The value that switches a guessed highlight off. */
  public static final String NO_HIGHLIGHT = "none";

  public PackConfig {
    filePatterns = filePatterns == null ? null : List.copyOf(filePatterns);
    completionTriggerCharacters = List.copyOf(completionTriggerCharacters);
    // In file order, so that problems are reported in that order.
    highlights = Collections.unmodifiableMap(new LinkedHashMap<>(highlights));
    definitions = definitions == null ? null : List.copyOf(definitions);
    references = references == null ? null : List.copyOf(references);
    warnings = List.copyOf(warnings);
  }

  /**
   * A rule that defines a name.
   *
   * @param rule the parser rule
   * @param names the token names that hold the name
   * @param kind the definition kind, in lower case, such as {@code function}
   * @param namePattern picks the name out of the token's text, or {@code null}
   * @param each whether every name token in the rule is a name of its own
   */
  public record DefinitionConfig(
      String rule, List<String> names, String kind, String namePattern, boolean each) {

    public DefinitionConfig {
      names = List.copyOf(names);
    }
  }

  /**
   * A rule that uses a name.
   *
   * @param rule the parser rule
   * @param names the token names that hold the name
   * @param each whether every name token in the rule is a use of its own
   * @param to the definition kinds a use can mean, in lower case; empty for any
   */
  public record ReferenceConfig(String rule, List<String> names, boolean each, List<String> to) {

    public ReferenceConfig {
      names = List.copyOf(names);
      to = List.copyOf(to);
    }
  }
}
