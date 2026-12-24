package io.github.antlr4ide.lsp.generator;

import java.util.List;

/**
 * A parser rule of the grammar, with what its body refers to.
 *
 * @param name the rule's name
 * @param ruleRefs the other rules it uses, in order of first use
 * @param tokenRefs the tokens it uses by name, in order of first use, {@code EOF} included
 * @param singleTokenAlts the tokens that make up a whole alternative on their own, as {@code ID} in
 *     {@code expr : ID | NUMBER}
 * @param oneTokenPerAlt whether every alternative is one token apart from optional parts, as in
 *     {@code terminalDef : TOKEN_REF elementOptions? | STRING_LITERAL elementOptions?}
 */
public record ParserRule(
    String name,
    List<String> ruleRefs,
    List<String> tokenRefs,
    List<String> singleTokenAlts,
    boolean oneTokenPerAlt) {

  public ParserRule {
    ruleRefs = List.copyOf(ruleRefs);
    tokenRefs = List.copyOf(tokenRefs);
    singleTokenAlts = List.copyOf(singleTokenAlts);
  }

  /** Whether the rule matches up to the end of the input. */
  public boolean usesEof() {
    return tokenRefs.contains("EOF");
  }
}
