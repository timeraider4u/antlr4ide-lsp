package io.github.antlr4ide.lsp.generator;

import io.github.antlr4ide.lsp.generator.ResolvedPack.DefinitionSpec;
import io.github.antlr4ide.lsp.generator.ResolvedPack.ReferenceSpec;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Candidate definitions and references, found from rule names. A grammar cannot say whether a name
 * is defined or used, so these are only printed for a person to check; they never enter the config
 * file by themselves. Where a rule's name and its shape disagree, nothing is suggested: an entry
 * left out is added by hand, while a wrong one misleads.
 */
final class Suggestions {

  private static final Pattern DEFINITION_RULE =
      Pattern.compile("(?i).*(decl|declaration|def|definition|spec)");
  private static final Pattern REFERENCE_RULE = Pattern.compile("(?i).*(ref|reference)");

  private final GrammarModel model;

  private Suggestions(GrammarModel model) {
    this.model = model;
  }

  /** The text that scaffold and explain print. */
  static String text(GrammarModel model, String configFile) {
    List<DefinitionSpec> definitions = definitions(model);
    List<ReferenceSpec> references = references(model);
    if (definitions.isEmpty() && references.isEmpty()) {
      return "No candidates for definitions and references were found from rule names. Without"
          + " them the outline stays empty and go to definition does nothing; add them to "
          + configFile
          + " by hand.\n";
    }
    return "Candidate definitions and references, found from rule names. Check each one, then"
        + " copy what fits into "
        + configFile
        + ":\n"
        + ConfigJson.entries(definitions, references);
  }

  /**
   * Rules named like {@code varDecl} or {@code ruleSpec} that hold a name. A rule that is only a
   * token, such as {@code terminalDef : TOKEN_REF elementOptions?}, is a use despite its name.
   */
  static List<DefinitionSpec> definitions(GrammarModel model) {
    return new Suggestions(model).definitions();
  }

  /** Rules named like {@code typeRef}, and rules with an alternative that is only a name. */
  static List<ReferenceSpec> references(GrammarModel model) {
    return new Suggestions(model).references();
  }

  private List<DefinitionSpec> definitions() {
    var definitions = new ArrayList<DefinitionSpec>();
    for (ParserRule rule : model.rules()) {
      List<String> names = names(rule);
      if (DEFINITION_RULE.matcher(rule.name()).matches()
          && !names.isEmpty()
          && !rule.oneTokenPerAlt()) {
        definitions.add(new DefinitionSpec(rule.name(), names, kind(rule.name()), null, false));
      }
    }
    return definitions;
  }

  /**
   * As {@code ID} in {@code expr : ID | NUMBER}; rules that define or are only names are left out.
   */
  private List<ReferenceSpec> references() {
    var references = new ArrayList<ReferenceSpec>();
    for (ParserRule rule : model.rules()) {
      List<String> names;
      if (REFERENCE_RULE.matcher(rule.name()).matches()) {
        names = names(rule);
      } else if (DEFINITION_RULE.matcher(rule.name()).matches() || isNameRule(rule)) {
        continue;
      } else {
        names = rule.singleTokenAlts().stream().filter(Suggestions::isNameToken).toList();
      }
      if (!names.isEmpty()) {
        references.add(new ReferenceSpec(rule.name(), names, false, List.of()));
      }
    }
    return references;
  }

  /** The name tokens a rule holds itself or through a rule such as {@code identifier}. */
  private List<String> names(ParserRule rule) {
    Set<String> names = new LinkedHashSet<>();
    rule.tokenRefs().stream().filter(Suggestions::isNameToken).forEach(names::add);
    for (String ref : rule.ruleRefs()) {
      model.rule(ref).filter(this::isNameRule).ifPresent(r -> names.addAll(r.tokenRefs()));
    }
    return List.copyOf(names);
  }

  /** A rule that is only a choice of name tokens, such as {@code identifier : ID | TOKEN_REF}. */
  private boolean isNameRule(ParserRule rule) {
    return rule.ruleRefs().isEmpty()
        && !rule.tokenRefs().isEmpty()
        && rule.tokenRefs().stream().allMatch(Suggestions::isNameToken);
  }

  /** {@code ID}, {@code Identifier}, {@code NAME} and, as in grammars, {@code RULE_REF}. */
  private static boolean isNameToken(String tokenName) {
    return Guesses.isNameLike(tokenName) || Guesses.nameParts(tokenName).contains("REF");
  }

  private static DefinitionKind kind(String ruleName) {
    String name = ruleName.toLowerCase(Locale.ROOT);
    if (name.contains("func") || name.contains("method") || name.contains("rule")) {
      return DefinitionKind.FUNCTION;
    }
    if (name.contains("class") || name.contains("type")) {
      return DefinitionKind.CLASS;
    }
    if (name.contains("module") || name.contains("grammar") || name.contains("package")) {
      return DefinitionKind.MODULE;
    }
    if (name.contains("const")) {
      return DefinitionKind.CONSTANT;
    }
    return DefinitionKind.VARIABLE;
  }
}
