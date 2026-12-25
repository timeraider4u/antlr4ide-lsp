package io.github.antlr4ide.lsp.generator;

import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.List;
import java.util.Map;

/**
 * The config file checked against the grammar, with every guess filled in: what the generated pack
 * does.
 *
 * @param id the pack's id
 * @param filePatterns the file names or globs the pack handles
 * @param startRule the parser rule that matches a whole file
 * @param completionTriggerCharacters characters after which completion opens by itself
 * @param highlights every highlighted token, in token type order
 * @param definitions the rules that define names
 * @param references the rules that use names
 * @param definitionsGuessed whether the definitions are guesses, as the config file says {@code
 *     null}
 * @param referencesGuessed whether the references are guesses
 */
public record ResolvedPack(
    String id,
    List<String> filePatterns,
    String startRule,
    List<String> completionTriggerCharacters,
    Map<TokenInfo, Highlight> highlights,
    List<DefinitionSpec> definitions,
    List<ReferenceSpec> references,
    boolean definitionsGuessed,
    boolean referencesGuessed) {

  public ResolvedPack {
    filePatterns = List.copyOf(filePatterns);
    completionTriggerCharacters = List.copyOf(completionTriggerCharacters);
    // Callers pass an ordered map; it stays the caller's and must not change afterwards.
    highlights = java.util.Collections.unmodifiableMap(highlights);
    definitions = List.copyOf(definitions);
    references = List.copyOf(references);
  }

  /**
   * A rule that defines a name, as {@link io.github.antlr4ide.lsp.pack.Definition} takes it.
   *
   * @param rule the parser rule
   * @param names the token names that hold the name
   * @param kind what the rule defines
   * @param namePattern picks the name out of the token's text, or {@code null}
   * @param each whether every name token in the rule is a name of its own
   */
  public record DefinitionSpec(
      String rule, List<String> names, DefinitionKind kind, String namePattern, boolean each) {

    public DefinitionSpec {
      names = List.copyOf(names);
    }
  }

  /**
   * A rule that uses a name, as {@link io.github.antlr4ide.lsp.pack.Reference} takes it.
   *
   * @param rule the parser rule
   * @param names the token names that hold the name
   * @param each whether every name token in the rule is a use of its own
   * @param to the definition kinds a use can mean; empty for any
   */
  public record ReferenceSpec(
      String rule, List<String> names, boolean each, List<DefinitionKind> to) {

    public ReferenceSpec {
      names = List.copyOf(names);
      to = List.copyOf(to);
    }
  }
}
