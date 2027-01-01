package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

  private static final Language REQUIRED =
      new Language("let", TestGrammars.let(), List.of("*.let"));

  private static final SettingsReader SETTINGS = new SettingsReader();

  private static ResolvedPack resolve(Language language, PackSettings settings) {
    return Resolver.resolve(LET, language, settings);
  }

  private static ResolvedPack resolve(Language language) {
    return resolve(language, PackSettings.NONE);
  }

  private static ResolvedPack navigation(String navigation) {
    return resolve(
        REQUIRED, new PackSettings(null, SETTINGS.parseNavigation("navigation.json", navigation)));
  }

  private static List<String> problems(Language language) {
    return assertThrows(GeneratorException.class, () -> resolve(language)).problems();
  }

  private static List<String> navigationProblems(String navigation) {
    return assertThrows(GeneratorException.class, () -> navigation(navigation)).problems();
  }

  private static Map<String, Highlight> byKey(ResolvedPack pack) {
    var byKey = new LinkedHashMap<String, Highlight>();
    pack.highlights().forEach((token, highlight) -> byKey.put(token.key(), highlight));
    return byKey;
  }

  @Test
  void guessedHighlightsAndNavigation() {
    ResolvedPack pack = resolve(REQUIRED);
    assertEquals(
        Map.of(
            "'let'", Highlight.KEYWORD,
            "'delete'", Highlight.KEYWORD,
            "'print'", Highlight.KEYWORD,
            "'='", Highlight.OPERATOR,
            "ID", Highlight.NAME,
            "NUMBER", Highlight.NUMBER,
            "STRING", Highlight.STRING,
            "LINE_COMMENT", Highlight.COMMENT),
        byKey(pack));
    assertEquals(Suggestions.definitions(LET), pack.definitions());
    assertEquals(Suggestions.references(LET), pack.references());
    assertTrue(pack.navigationGuessed());
  }

  @Test
  void theSettingsFilesReplaceTheGuesses() {
    ResolvedPack pack = resolve(REQUIRED, SETTINGS.read(TestGrammars.resource("settings/let")));
    // Only what the file lists: '=' is left out, and 'print' is a function.
    Map<String, Highlight> byKey = byKey(pack);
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
    assertEquals(
        List.of(new DefinitionSpec("letDecl", List.of("ID"), DefinitionKind.VARIABLE, null, false)),
        pack.definitions());
    assertEquals(2, pack.references().size());
    assertFalse(pack.navigationGuessed());
  }

  @Test
  void definitionsAndReferences() {
    ResolvedPack pack =
        navigation(
            "{\"definitions\": [{\"rule\": \"letDecl\", \"name\": \"ID\","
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
  void anEmptyNavigationFileMeansNone() {
    ResolvedPack pack = navigation("{}");
    assertEquals(List.of(), pack.definitions());
    assertEquals(List.of(), pack.references());
  }

  @Test
  void theStartRuleIsTheFirstParserRuleUnlessSet() {
    assertEquals("prog", resolve(REQUIRED).startRule());
    var set = new Language("let", TestGrammars.let(), List.of("*.let"), "stmt", List.of("="));
    ResolvedPack pack = resolve(set);
    assertEquals("stmt", pack.startRule());
    assertEquals(List.of("="), pack.completionTriggerCharacters());
  }

  @Test
  void missingFilePatterns() {
    assertEquals(
        List.of("antlr4ide.languages.let: filePatterns: missing; for example [\"*.let\"]"),
        problems(new Language("let", TestGrammars.let(), List.of())));
  }

  @Test
  void badValues() {
    assertEquals(
        List.of(
            "antlr4ide.languages.Let: name: must be lower case letters, digits and '-', starting"
                + " with a letter",
            "antlr4ide.languages.Let: filePatterns: must not hold an empty pattern",
            "antlr4ide.languages.Let: startRule: no parser rule program in the grammar",
            "antlr4ide.languages.Let: openCompletionAfter: must not hold an empty string"),
        problems(new Language("Let", TestGrammars.let(), List.of(" "), "program", List.of(""))));
  }

  @Test
  void aGrammarWithoutParserRules() {
    GrammarModel model =
        new GrammarModel(
            "Empty",
            null,
            "EmptyParser",
            "EmptyLexer",
            null,
            List.of(),
            List.of(),
            List.of(),
            null);
    var e =
        assertThrows(
            GeneratorException.class,
            () ->
                Resolver.resolve(
                    model, new Language("empty", List.of(), List.of("*.e")), PackSettings.NONE));
    assertEquals(
        List.of(
            "antlr4ide.languages.empty: startRule: the grammar has no parser rule to start from"),
        e.problems());
  }

  @Test
  void badHighlights() {
    var highlighting =
        SETTINGS.parseHighlighting(
            "highlighting.json", "{\"IDENT\": \"keyword\", \"ID\": \"bold\", \"'='\": \"none\"}");
    assertEquals(
        List.of(
            "highlighting.json: IDENT: no such token in the grammar",
            "highlighting.json: ID: unknown highlight \"bold\"; expected one of"
                + " keyword, name, string, number, comment, operator, function, type",
            "highlighting.json: '=': unknown highlight \"none\"; expected one of"
                + " keyword, name, string, number, comment, operator, function, type"),
        assertThrows(
                GeneratorException.class,
                () -> resolve(REQUIRED, new PackSettings(highlighting, null)))
            .problems());
  }

  @Test
  void badDefinitions() {
    assertEquals(
        List.of(
            "navigation.json: definitions[0].rule: no parser rule letStmt in the grammar",
            "navigation.json: definitions[0].name: no token IDENT in the grammar",
            "navigation.json: definitions[0].namePattern: not a valid regular expression:"
                + " Unclosed group",
            "navigation.json: definitions[0].kind: unknown kind \"var\"; expected one of"
                + " variable, constant, function, class, module, property, field, enum_member",
            "navigation.json: definitions[1].rule: missing",
            "navigation.json: definitions[1].name: missing: the token that holds the name,"
                + " such as \"ID\"",
            "navigation.json: definitions[1].kind: missing; expected one of variable, constant,"
                + " function, class, module, property, field, enum_member"),
        navigationProblems(
            "{\"definitions\": [{\"rule\": \"letStmt\", \"name\": \"IDENT\","
                + " \"kind\": \"var\", \"namePattern\": \"(\"}, {}]}"));
  }

  @Test
  void referenceToAKindNoDefinitionHas() {
    assertEquals(
        List.of(
            "navigation.json: references[0].to: no definition has the kind \"function\"",
            "navigation.json: references[0].to: unknown kind \"fn\"; expected one of variable,"
                + " constant, function, class, module, property, field, enum_member"),
        navigationProblems(
            "{\"definitions\": [{\"rule\": \"letDecl\", \"name\": \"ID\","
                + " \"kind\": \"variable\"}], \"references\": [{\"rule\": \"varRef\","
                + " \"name\": \"ID\", \"to\": [\"function\", \"fn\"]}]}"));
  }

  @Test
  void namesAndKindsListedTwice() {
    // Set.of in the generated pack would throw when the pack loads.
    assertEquals(
        List.of(
            "navigation.json: definitions[0].name: ID is listed twice",
            "navigation.json: references[0].name: ID is listed twice",
            "navigation.json: references[0].to: \"variable\" is listed twice"),
        navigationProblems(
            "{\"definitions\": [{\"rule\": \"letDecl\", \"name\": [\"ID\", \"ID\"],"
                + " \"kind\": \"variable\"}], \"references\": [{\"rule\": \"varRef\","
                + " \"name\": [\"ID\", \"ID\"], \"to\": [\"variable\", \"variable\"]}]}"));
  }
}
