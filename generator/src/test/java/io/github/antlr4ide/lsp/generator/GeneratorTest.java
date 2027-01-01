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

  private static GenerateRequest request(Language language, Path out, Path settings) {
    return new GenerateRequest(language, LET_PACKAGE, out, null, List.of(), settings, false);
  }

  private static LanguagePack generateLet(Path dir) throws Exception {
    List<Path> grammars = TestGrammars.copy(dir.resolve("antlr"), TestGrammars.let());
    Path out = dir.resolve("out");
    Generator.GenerateResult result =
        new Generator().generate(request(TestGrammars.let(grammars), out, TestGrammars.settings()));
    Path sources = out.resolve("main/java");
    assertEquals(sources.resolve("com/example/let/LetPackBase.java"), result.baseClass());
    // The generated pack class compiles with the base class.
    return Compiled.pack(grammars, LET_PACKAGE, sources, "LetPack");
  }

  @Test
  void generatedPackHoldsTheEntryAndTheSettings(@TempDir Path dir) throws Exception {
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
    List<Path> grammars = TestGrammars.copy(dir.resolve("antlr"), TestGrammars.let());
    var language = new Language("let-lang", grammars, List.of("*.let"));
    Path settings =
        TestGrammars.settings(
            dir,
            "let-lang",
            "navigation.json",
            "{\"definitions\": [{\"rule\": \"letDecl\", \"name\": \"ID\","
                + " \"kind\": \"constant\", \"each\": true, \"namePattern\": \"\\\"(\\\\w+)\"}],"
                + " \"references\": []}");
    Path out = dir.resolve("out");
    new Generator().generate(request(language, out, settings));
    LanguagePack pack =
        Compiled.pack(grammars, LET_PACKAGE, out.resolve("main/java"), "LetLangPack");
    Definition definition = pack.definitions().get(0);
    assertTrue(definition.each());
    assertEquals("\"(\\w+)", definition.namePattern().pattern());
    assertEquals(List.of(), pack.references());
  }

  @Test
  void generatedSettingsFilesHoldTheGuesses(@TempDir Path dir) throws IOException {
    Language language =
        TestGrammars.let(TestGrammars.copy(dir.resolve("antlr"), TestGrammars.let()));
    Path out = dir.resolve("out");
    // Written even though the pack has settings files of its own.
    Generator.GenerateResult result =
        new Generator().generate(request(language, out, TestGrammars.settings()));
    assertEquals(out.resolve("highlighting.json"), result.highlighting());
    assertEquals(out.resolve("navigation.json"), result.navigation());
    String highlighting = Files.readString(result.highlighting());
    assertTrue(highlighting.contains("\"'print'\": \"keyword\""), highlighting);
    assertTrue(highlighting.contains("\"'='\": \"operator\""), highlighting);
    // As the pack's own files, they give the same pack as the guesses.
    Path copies = Files.createDirectories(dir.resolve("copies/let"));
    Files.copy(result.highlighting(), copies.resolve("highlighting.json"));
    Files.copy(result.navigation(), copies.resolve("navigation.json"));
    GrammarModel model = TestGrammars.letModel();
    ResolvedPack guessed = Resolver.resolve(model, language, PackSettings.NONE);
    ResolvedPack own = Resolver.resolve(model, language, new SettingsReader().read(copies));
    assertEquals(guessed.highlights(), own.highlights());
    assertEquals(guessed.definitions(), own.definitions());
    assertEquals(guessed.references(), own.references());
  }

  @Test
  void packageFromTheHeader(@TempDir Path dir) throws IOException {
    List<Path> grammars = TestGrammars.copy(dir.resolve("antlr"), TestGrammars.calc());
    Path out = dir.resolve("out");
    Generator.GenerateResult result =
        new Generator()
            .generate(
                new GenerateRequest(new Language("calc", grammars, List.of("*.calc")), null, out));
    assertEquals(out.resolve("main/java/com/example/calc/CalcPackBase.java"), result.baseClass());
    // Nothing is written next to the grammars.
    assertEquals(List.of(), result.notes());
    try (var files = Files.list(dir.resolve("antlr"))) {
      assertTrue(files.allMatch(f -> f.toString().endsWith(".g4")));
    }
  }

  @Test
  void noSettingsFolderWithoutAValidId(@TempDir Path dir) {
    var language = new Language("../let", TestGrammars.let(), List.of("*.let"));
    var request = request(language, dir.resolve("out"), TestGrammars.settings());
    var e = assertThrows(GeneratorException.class, () -> new Generator().generate(request));
    assertTrue(e.getMessage().startsWith("antlr4ide.languages.../let: name: "), e.getMessage());
  }

  @Test
  void noPackage(@TempDir Path dir) {
    var request = new GenerateRequest(TestGrammars.letLanguage(), null, dir.resolve("out"));
    var e = assertThrows(GeneratorException.class, () -> new Generator().generate(request));
    assertTrue(e.getMessage().startsWith("no Java package"), e.getMessage());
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
  void packageDifferentFromTheHeader(@TempDir Path dir) throws IOException {
    // ANTLR would write both package lines into the parser.
    List<Path> grammars = TestGrammars.copy(dir, TestGrammars.calc());
    var request =
        new GenerateRequest(
            new Language("calc", grammars, List.of("*.calc")), "com.other", dir.resolve("out"));
    var e = assertThrows(GeneratorException.class, () -> new Generator().generate(request));
    assertTrue(
        e.getMessage().contains("differs from the package com.example.calc"), e.getMessage());
  }

  @Test
  void tokenOnlyTheParserDeclares(@TempDir Path dir) throws Exception {
    List<Path> grammars =
        TestGrammars.copy(
            dir,
            List.of(
                TestGrammars.resource("extra/ExtraParser.g4"),
                TestGrammars.resource("extra/ExtraLexer.g4")));
    Path settings =
        TestGrammars.settings(dir, "extra", "highlighting.json", "{\"EXTRA\": \"keyword\"}");
    Path out = dir.resolve("out");
    new Generator()
        .generate(
            new GenerateRequest(
                new Language("extra", grammars, List.of("*.x"), "prog", List.of()),
                "com.example.x",
                out,
                null,
                List.of(),
                settings,
                false));
    LanguagePack pack =
        Compiled.pack(grammars, "com.example.x", out.resolve("main/java"), "ExtraPack");
    // ID is 1 and WS 2 in the lexer; the parser gives EXTRA the next type.
    assertEquals(Highlight.KEYWORD, pack.highlights().get(3));
  }
}
