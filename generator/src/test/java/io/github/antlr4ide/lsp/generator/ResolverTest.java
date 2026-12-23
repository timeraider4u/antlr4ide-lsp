package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.antlr4ide.lsp.generator.ResolvedPack.DefinitionSpec;
import io.github.antlr4ide.lsp.generator.ResolvedPack.ReferenceSpec;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ResolverTest {

  private static final GrammarModel LET = TestGrammars.letModel();

  private static ResolvedPack resolve(String json) {
    PackConfig config = new ConfigReader().parse("Let.antlr4ide.json", json);
    return Resolver.resolve(LET, config, "Let.antlr4ide.json");
  }

  private static List<String> problems(String json) {
    return assertThrows(GeneratorException.class, () -> resolve(json)).problems();
  }

  private static final String REQUIRED =
      "\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\"";

  @Test
  void guessedHighlightsWithExceptions() {
    ResolvedPack pack =
        Resolver.resolve(
            LET,
            new ConfigReader().read(TestGrammars.resource("let/Let.antlr4ide.json")),
            "Let.antlr4ide.json");
    var byKey = new LinkedHashMap<String, Highlight>();
    pack.highlights().forEach((token, highlight) -> byKey.put(token.key(), highlight));
    assertEquals(
        Map.of(
            "'let'", Highlight.KEYWORD,
            "'delete'", Highlight.KEYWORD,
            "'print'", Highlight.FUNCTION,
            "ID", Highlight.NAME,
            "NUMBER", Highlight.NUMBER,
            "STRING", Highlight.STRING,
            "LINE_COMMENT", Highlight.COMMENT),
        byKey);
    // In token type order, so that the generated code is stable.
    assertEquals(
        List.of("'let'", "'delete'", "'print'", "ID", "NUMBER", "STRING", "LINE_COMMENT"),
        List.copyOf(byKey.keySet()));
  }

  @Test
  void definitionsAndReferences() {
    ResolvedPack pack =
        resolve(
            "{"
                + REQUIRED
                + ", \"definitions\": [{\"rule\": \"letDecl\", \"name\": \"ID\","
                + " \"kind\": \"enum_member\", \"each\": true, \"namePattern\": \"(\\\\w+)\"}],"
                + " \"references\": [{\"rule\": \"varRef\", \"name\": \"ID\", \"to\": [\"enum_member\"]}]}");
    assertEquals(
        List.of(
            new DefinitionSpec(
                "letDecl", List.of("ID"), DefinitionKind.ENUM_MEMBER, "(\\w+)", true)),
        pack.definitions());
    assertEquals(
        List.of(
            new ReferenceSpec("varRef", List.of("ID"), false, List.of(DefinitionKind.ENUM_MEMBER))),
        pack.references());
    assertFalse(pack.highlights().isEmpty());
  }

  @Test
  void missingRequiredValues() {
    assertEquals(
        List.of(
            "Let.antlr4ide.json: id: missing; for example \"let\"",
            "Let.antlr4ide.json: filePatterns: missing; for example [\"*.let\"]",
            "Let.antlr4ide.json: startRule: missing; for example \"prog\""),
        problems("{}"));
  }

  @Test
  void badValues() {
    assertEquals(
        List.of(
            "Let.antlr4ide.json: id: must be lower case letters, digits and '-', starting with a"
                + " letter",
            "Let.antlr4ide.json: filePatterns: must not hold an empty pattern",
            "Let.antlr4ide.json: startRule: no parser rule program in the grammar",
            "Let.antlr4ide.json: completionTriggerCharacters: must not hold an empty string"),
        problems(
            "{\"id\": \"Let\", \"filePatterns\": [\" \"], \"startRule\": \"program\","
                + " \"completionTriggerCharacters\": [\"\"]}"));
  }

  @Test
  void badHighlights() {
    assertEquals(
        List.of(
            "Let.antlr4ide.json: highlights.IDENT: no such token in the grammar",
            "Let.antlr4ide.json: highlights.ID: unknown highlight \"bold\"; expected one of"
                + " keyword, name, string, number, comment, operator, function, type or none"),
        problems("{" + REQUIRED + ", \"highlights\": {\"IDENT\": \"keyword\", \"ID\": \"bold\"}}"));
  }

  @Test
  void badDefinitions() {
    assertEquals(
        List.of(
            "Let.antlr4ide.json: definitions[0].rule: no parser rule letStmt in the grammar",
            "Let.antlr4ide.json: definitions[0].name: no token IDENT in the grammar",
            "Let.antlr4ide.json: definitions[0].namePattern: not a valid regular expression:"
                + " Unclosed group",
            "Let.antlr4ide.json: definitions[0].kind: unknown kind \"var\"; expected one of"
                + " variable, constant, function, class, module, property, field, enum_member",
            "Let.antlr4ide.json: definitions[1].rule: missing",
            "Let.antlr4ide.json: definitions[1].name: missing: the token that holds the name,"
                + " such as \"ID\"",
            "Let.antlr4ide.json: definitions[1].kind: missing; expected one of variable, constant,"
                + " function, class, module, property, field, enum_member"),
        problems(
            "{"
                + REQUIRED
                + ", \"definitions\": [{\"rule\": \"letStmt\", \"name\": \"IDENT\","
                + " \"kind\": \"var\", \"namePattern\": \"(\"}, {}]}"));
  }

  @Test
  void referenceToAKindNoDefinitionHas() {
    assertEquals(
        List.of(
            "Let.antlr4ide.json: references[0].to: no definition has the kind \"function\"",
            "Let.antlr4ide.json: references[0].to: unknown kind \"fn\"; expected one of variable,"
                + " constant, function, class, module, property, field, enum_member"),
        problems(
            "{"
                + REQUIRED
                + ", \"definitions\": [{\"rule\": \"letDecl\", \"name\": \"ID\","
                + " \"kind\": \"variable\"}], \"references\": [{\"rule\": \"varRef\","
                + " \"name\": \"ID\", \"to\": [\"function\", \"fn\"]}]}"));
  }

  @Test
  void namesAndKindsListedTwice() {
    // Set.of in the generated pack would throw when the pack loads.
    assertEquals(
        List.of(
            "Let.antlr4ide.json: definitions[0].name: ID is listed twice",
            "Let.antlr4ide.json: references[0].name: ID is listed twice",
            "Let.antlr4ide.json: references[0].to: \"variable\" is listed twice"),
        problems(
            "{"
                + REQUIRED
                + ", \"definitions\": [{\"rule\": \"letDecl\", \"name\": [\"ID\", \"ID\"],"
                + " \"kind\": \"variable\"}], \"references\": [{\"rule\": \"varRef\","
                + " \"name\": [\"ID\", \"ID\"], \"to\": [\"variable\", \"variable\"]}]}"));
  }
}
