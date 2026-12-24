package io.github.antlr4ide.lsp.generator;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.antlr.v4.parse.ANTLRParser;
import org.antlr.v4.tool.Grammar;
import org.antlr.v4.tool.Rule;
import org.antlr.v4.tool.ast.GrammarAST;

/** The parser rules of a grammar and what each one refers to. */
final class GrammarRules {

  private GrammarRules() {}

  static List<ParserRule> of(Grammar grammar) {
    return grammar.rules.values().stream()
        .filter(rule -> !Grammar.isTokenName(rule.name))
        .map(GrammarRules::rule)
        .toList();
  }

  private static ParserRule rule(Rule rule) {
    // The rule's own name, and recursion, are not uses by another rule.
    var ruleRefs = new LinkedHashSet<String>();
    for (GrammarAST node : rule.ast.getNodesWithType(ANTLRParser.RULE_REF)) {
      if (!node.getText().equals(rule.name)) {
        ruleRefs.add(node.getText());
      }
    }
    var tokenRefs = new LinkedHashSet<String>();
    for (GrammarAST node : rule.ast.getNodesWithType(ANTLRParser.TOKEN_REF)) {
      tokenRefs.add(node.getText());
    }
    return new ParserRule(
        rule.name,
        List.copyOf(ruleRefs),
        List.copyOf(tokenRefs),
        singleTokenAlts(rule),
        oneTokenPerAlt(rule));
  }

  private static boolean oneTokenPerAlt(Rule rule) {
    for (int i = 1; i <= rule.numberOfAlts; i++) {
      GrammarAST alt = rule.alt[i].ast;
      int tokens = 0;
      for (int c = 0; c < alt.getChildCount(); c++) {
        int type = alt.getChild(c).getType();
        if (type == ANTLRParser.TOKEN_REF || type == ANTLRParser.STRING_LITERAL) {
          tokens++;
        } else if (type != ANTLRParser.OPTIONAL && type != ANTLRParser.CLOSURE) {
          return false;
        }
      }
      if (tokens != 1) {
        return false;
      }
    }
    return true;
  }

  private static List<String> singleTokenAlts(Rule rule) {
    Set<String> tokens = new LinkedHashSet<>();
    for (int i = 1; i <= rule.numberOfAlts; i++) {
      GrammarAST alt = rule.alt[i].ast;
      if (alt.getChildCount() == 1 && alt.getChild(0).getType() == ANTLRParser.TOKEN_REF) {
        tokens.add(alt.getChild(0).getText());
      }
    }
    return List.copyOf(tokens);
  }
}
