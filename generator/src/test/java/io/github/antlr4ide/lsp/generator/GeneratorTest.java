package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Parser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GeneratorTest {

  private static final String LET_PACKAGE = "com.example.let";

  private static LanguagePack generateLet(Path dir) throws Exception {
    Path sources = dir.resolve("src");
    var request = new GenerateRequest(TestGrammars.let(), null, LET_PACKAGE, sources);
    Generator.GenerateResult result = new Generator().generate(request);
    assertEquals(sources.resolve("com/example/let/LetPackBase.java"), result.baseClass());
    Files.writeString(
        sources.resolve("com/example/let/LetPack.java"),
        "package com.example.let;\npublic final class LetPack extends LetPackBase {}\n");
    return Compiled.pack(TestGrammars.let(), LET_PACKAGE, sources, "LetPack");
  }

  @Test
  void generatedPackHoldsTheConfig(@TempDir Path dir) throws Exception {
    LanguagePack pack = generateLet(dir);
    assertEquals("let", pack.id());
    assertEquals(List.of("*.let"), pack.filePatterns());
    assertEquals("prog", pack.startRule());
    assertEquals(List.of("="), pack.completionTriggerCharacters());
    int id = tokenType(pack, "ID");
    int ruleLetDecl = ruleIndex(pack, "letDecl");
    assertEquals(
        List.of(new Definition(ruleLetDecl, Set.of(id), DefinitionKind.VARIABLE, null, false)),
        pack.definitions());
    assertEquals(
        List.of(
            new Reference(
                ruleIndex(pack, "varRef"), Set.of(id), false, Set.of(DefinitionKind.VARIABLE)),
            new Reference(ruleIndex(pack, "expr"), Set.of(id), false, Set.of())),
        pack.references());
    assertEquals(Highlight.NAME, pack.highlights().get(id));
    assertEquals(Highlight.FUNCTION, pack.highlights().get(literalType(pack, "'print'")));
    assertEquals(null, pack.highlights().get(literalType(pack, "'='")));
    assertEquals(7, pack.highlights().size());
  }

  @Test
  void generatedPackParses(@TempDir Path dir) throws Exception {
    LanguagePack pack = generateLet(dir);
    var lexer = pack.createLexer(CharStreams.fromString("let x = 1; print x;"));
    Parser parser = pack.createParser(new CommonTokenStream(lexer));
    parser.removeErrorListeners();
    parser.getClass().getMethod(pack.startRule()).invoke(parser);
    assertEquals(0, parser.getNumberOfSyntaxErrors());
  }

  @Test
  void namePatternAndEachAreWritten(@TempDir Path dir) throws Exception {
    Path config = dir.resolve("Let.antlr4ide.json");
    Files.writeString(
        config,
        "{\"id\": \"let-lang\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\","
            + " \"definitions\": [{\"rule\": \"letDecl\", \"name\": \"ID\", \"kind\": \"constant\","
            + " \"each\": true, \"namePattern\": \"\\\"(\\\\w+)\"}], \"references\": []}");
    Path sources = dir.resolve("src");
    new Generator().generate(new GenerateRequest(TestGrammars.let(), config, LET_PACKAGE, sources));
    Files.writeString(
        sources.resolve("com/example/let/LetLangPack.java"),
        "package com.example.let;\npublic final class LetLangPack extends LetLangPackBase {}\n");
    LanguagePack pack = Compiled.pack(TestGrammars.let(), LET_PACKAGE, sources, "LetLangPack");
    Definition definition = pack.definitions().get(0);
    assertTrue(definition.each());
    assertEquals("\"(\\w+)", definition.namePattern().pattern());
    assertEquals(List.of(), pack.references());
  }

  @Test
  void resolvedConfigIsAConfigFileItself(@TempDir Path dir) throws IOException {
    Path sources = dir.resolve("src");
    Generator.GenerateResult result =
        new Generator()
            .generate(new GenerateRequest(TestGrammars.let(), null, LET_PACKAGE, sources));
    assertEquals(sources.resolve("Let.antlr4ide.resolved.json"), result.resolvedConfig());
    PackConfig again = new ConfigReader().read(result.resolvedConfig());
    GrammarModel model = TestGrammars.letModel();
    assertEquals(result.pack(), Resolver.resolve(model, again, "resolved"));
    String text = Files.readString(result.resolvedConfig());
    assertTrue(text.contains("\"'print'\": \"function\""), text);
    assertTrue(text.contains("\"'='\": \"none\""), text);
  }

  @Test
  void packageFromTheHeader(@TempDir Path dir) {
    Path config = dir.resolve("Calc.antlr4ide.json");
    var request = new GenerateRequest(TestGrammars.calc(), config, null, dir.resolve("src"));
    var e = assertThrows(GeneratorException.class, () -> new Generator().generate(request));
    // The package came from the header: only the missing config file is reported.
    assertEquals(
        List.of(config + ": no config file; scaffold, or generate --write-config, writes one"),
        e.problems());
  }

  @Test
  void noPackage(@TempDir Path dir) throws IOException {
    Path config = dir.resolve("Let.antlr4ide.json");
    Files.writeString(
        config, "{\"id\": \"let\", \"filePatterns\": [\"*.let\"], \"startRule\": \"prog\"}");
    var request = new GenerateRequest(TestGrammars.let(), config, null, dir.resolve("src"));
    var e = assertThrows(GeneratorException.class, () -> new Generator().generate(request));
    assertTrue(e.getMessage().startsWith("no Java package"), e.getMessage());
  }

  @Test
  void explain() {
    String text = new Generator().explain(TestGrammars.let(), null);
    assertTrue(text.startsWith("Resolved config, guesses included:\n{\n  \"id\": \"let\""), text);
    assertTrue(text.contains("\"LINE_COMMENT\": \"comment\""), text);
    assertTrue(text.contains("while Let.antlr4ide.json says \"definitions\": null"), text);
  }

  private static int tokenType(LanguagePack pack, String name) {
    var lexer = pack.createLexer(CharStreams.fromString(""));
    for (int type = 1; type <= lexer.getVocabulary().getMaxTokenType(); type++) {
      if (name.equals(lexer.getVocabulary().getSymbolicName(type))) {
        return type;
      }
    }
    throw new AssertionError("no token " + name);
  }

  private static int literalType(LanguagePack pack, String literal) {
    var lexer = pack.createLexer(CharStreams.fromString(""));
    for (int type = 1; type <= lexer.getVocabulary().getMaxTokenType(); type++) {
      if (literal.equals(lexer.getVocabulary().getLiteralName(type))) {
        return type;
      }
    }
    throw new AssertionError("no literal " + literal);
  }

  private static int ruleIndex(LanguagePack pack, String rule) {
    var parser =
        pack.createParser(new CommonTokenStream(pack.createLexer(CharStreams.fromString(""))));
    return List.of(parser.getRuleNames()).indexOf(rule);
  }

  @Test
  void packageDifferentFromTheHeader(@TempDir Path dir) {
    // ANTLR would write both package lines into the parser.
    var request =
        new ScaffoldRequest(TestGrammars.calc(), dir, "com.other", List.of(), false, false);
    var e = assertThrows(GeneratorException.class, () -> new Generator().scaffold(request));
    assertTrue(
        e.getMessage().contains("differs from the package com.example.calc"), e.getMessage());
  }

  @Test
  void tokenOnlyTheParserDeclares(@TempDir Path dir) throws Exception {
    List<Path> grammars =
        List.of(
            TestGrammars.resource("extra/ExtraParser.g4"),
            TestGrammars.resource("extra/ExtraLexer.g4"));
    Path config = dir.resolve("Extra.antlr4ide.json");
    Files.writeString(
        config,
        "{\"id\": \"extra\", \"filePatterns\": [\"*.x\"], \"startRule\": \"prog\","
            + " \"highlights\": {\"EXTRA\": \"keyword\"}}");
    Path sources = dir.resolve("src");
    new Generator().generate(new GenerateRequest(grammars, config, "com.example.x", sources));
    Files.writeString(
        sources.resolve("com/example/x/ExtraPack.java"),
        "package com.example.x;\npublic final class ExtraPack extends ExtraPackBase {}\n");
    LanguagePack pack = Compiled.pack(grammars, "com.example.x", sources, "ExtraPack");
    // ID is 1 and WS 2 in the lexer; the parser gives EXTRA the next type.
    assertEquals(Highlight.KEYWORD, pack.highlights().get(3));
  }
}
