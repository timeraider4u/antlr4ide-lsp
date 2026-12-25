package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.generator.ResolvedPack.DefinitionSpec;
import io.github.antlr4ide.lsp.generator.ResolvedPack.ReferenceSpec;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SuggestionsTest {

  private static final List<ParserRule> RULES =
      List.of(
          new ParserRule(
              "file", List.of("ruleSpec", "constDecl"), List.of("EOF"), List.of(), false),
          new ParserRule("ruleSpec", List.of("identifier"), List.of("COLON"), List.of(), false),
          new ParserRule(
              "identifier", List.of(), List.of("RULE_REF", "TOKEN_REF"), List.of(), false),
          new ParserRule("constDecl", List.of(), List.of("CONST", "Identifier"), List.of(), false),
          new ParserRule("classDef", List.of(), List.of("CLASS", "LBRACE"), List.of(), false),
          new ParserRule("typeRef", List.of(), List.of("TYPE_NAME"), List.of(), false),
          new ParserRule(
              "expr",
              List.of("expr"),
              List.of("Identifier", "INT"),
              List.of("Identifier", "INT"),
              false));

  private static GrammarModel model() {
    return new GrammarModel(
        "X",
        Path.of("X.g4"),
        "XParser",
        "XLexer",
        null,
        RULES,
        List.of(),
        List.of(),
        EditorHints.NONE);
  }

  @Test
  void definitionsFromRuleNames() {
    // classDef holds no name token, so it is left out.
    assertEquals(
        List.of(
            new DefinitionSpec(
                "ruleSpec", List.of("RULE_REF", "TOKEN_REF"), DefinitionKind.FUNCTION, null, false),
            new DefinitionSpec(
                "constDecl", List.of("Identifier"), DefinitionKind.CONSTANT, null, false)),
        Suggestions.definitions(model()));
  }

  @Test
  void textListsBoth() {
    String text = Suggestions.text(model(), "X.antlr4ide.json");
    assertTrue(text.startsWith("Guessed definitions and references"), text);
    assertTrue(text.contains("\"rule\": \"typeRef\""), text);
    assertTrue(text.contains("\"rule\": \"expr\""), text);
    assertTrue(text.contains("\"kind\": \"constant\""), text);
  }

  @Test
  void referencesFromRuleNamesAndSingleNameAlternatives() {
    // ruleSpec and constDecl define, identifier is only a name: none of them is a use.
    assertEquals(
        List.of(
            new ReferenceSpec("typeRef", List.of("TYPE_NAME"), false, List.of()),
            new ReferenceSpec("expr", List.of("Identifier"), false, List.of())),
        Suggestions.references(model()));
  }

  @Test
  void nothingFound() {
    var model =
        new GrammarModel(
            "X",
            Path.of("X.g4"),
            "XParser",
            "XLexer",
            null,
            List.of(new ParserRule("file", List.of(), List.of("NUMBER"), List.of("NUMBER"), false)),
            List.of(),
            List.of(),
            EditorHints.NONE);
    assertTrue(
        Suggestions.text(model, "X.antlr4ide.json")
            .startsWith("No definitions or references could be guessed"));
  }

  @Test
  void kindsFromRuleNames() {
    String text =
        Suggestions.text(
            new GrammarModel(
                "X",
                Path.of("X.g4"),
                "P",
                "L",
                null,
                List.of(
                    new ParserRule("functionDef", List.of(), List.of("ID"), List.of(), false),
                    new ParserRule("moduleDecl", List.of(), List.of("ID"), List.of(), false),
                    new ParserRule("varDecl", List.of(), List.of("ID"), List.of(), false)),
                List.of(),
                List.of(),
                EditorHints.NONE),
            "X.antlr4ide.json");
    assertTrue(text.contains("\"kind\": \"function\""), text);
    assertTrue(text.contains("\"kind\": \"module\""), text);
    assertTrue(text.contains("\"kind\": \"variable\""), text);
  }

  @Test
  void ruleNamedLikeADefinitionThatIsOnlyAToken() {
    GrammarModel model =
        new GrammarReader().read(List.of(TestGrammars.resource("suggest/Mini.g4")));
    assertTrue(model.rule("nameDef").orElseThrow().oneTokenPerAlt());
    assertFalse(model.rule("ruleDef").orElseThrow().oneTokenPerAlt());
    // Name and shape disagree for nameDef, as for terminalDef in ANTLR's own grammar: no guess.
    assertEquals(
        List.of(
            new DefinitionSpec("ruleDef", List.of("NAME"), DefinitionKind.FUNCTION, null, false)),
        Suggestions.definitions(model));
    assertTrue(
        Suggestions.references(model).stream().noneMatch(r -> r.rule().equals("nameDef")),
        Suggestions.references(model).toString());
  }
}
