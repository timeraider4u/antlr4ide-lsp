package io.github.antlr4ide.lsp.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GrammarReaderTest {

  @Test
  void combinedGrammar() {
    GrammarModel model = TestGrammars.letModel();
    assertEquals("Let", model.name());
    assertEquals("LetParser", model.parserClass());
    assertEquals("LetLexer", model.lexerClass());
    assertNull(model.headerPackage());
    assertEquals(
        List.of("prog", "stmt", "letDecl", "deleteStmt", "printStmt", "varRef", "expr"),
        model.rules().stream().map(ParserRule::name).toList());
    assertEquals(
        model.parserGrammar().resolveSibling("Let.antlr4ide.json"), model.defaultConfigFile());
  }

  @Test
  void literalsOfACombinedGrammarGetMadeUpNames() {
    TokenInfo let = TestGrammars.letModel().token("'let'").orElseThrow();
    assertTrue(let.implicit());
    assertEquals("'let'", let.key());
    assertEquals("let", let.literalText());
    TokenInfo id = TestGrammars.letModel().token("ID").orElseThrow();
    assertEquals("ID", id.key());
    assertNull(id.literalText());
  }

  @Test
  void ruleReferences() {
    GrammarModel model = TestGrammars.letModel();
    ParserRule prog = model.rule("prog").orElseThrow();
    assertTrue(prog.usesEof());
    assertEquals(List.of("stmt"), prog.ruleRefs());
    ParserRule expr = model.rule("expr").orElseThrow();
    // Its own name and the recursion in '(' expr ')' are not uses by another rule.
    assertEquals(List.of(), expr.ruleRefs());
    assertEquals(List.of("ID", "NUMBER", "STRING"), expr.singleTokenAlts());
  }

  @Test
  void splitGrammarsInAnyOrder() {
    GrammarModel model = TestGrammars.calcModel();
    assertEquals("Calc", model.name());
    assertEquals("CalcParser", model.parserClass());
    assertEquals("CalcLexer", model.lexerClass());
    assertEquals("com.example.calc", model.headerPackage());
    assertEquals("'+'", model.token("PLUS").orElseThrow().literal());
    assertEquals(model.token("PLUS"), model.token("'+'"));
  }

  @Test
  void grammarErrorsAreReported() {
    var e =
        assertThrows(
            GeneratorException.class,
            () -> new GrammarReader().read(List.of(TestGrammars.resource("broken.g4"))));
    assertTrue(e.problems().get(0).contains("undefinedRule"), e.getMessage());
  }

  @Test
  void missingFile(@TempDir Path dir) {
    Path missing = dir.resolve("Missing.g4");
    var e =
        assertThrows(GeneratorException.class, () -> new GrammarReader().read(List.of(missing)));
    assertEquals(List.of(missing + ": no such grammar file"), e.problems());
  }

  @Test
  void noFiles() {
    assertThrows(GeneratorException.class, () -> new GrammarReader().read(List.of()));
  }

  @Test
  void onlyALexerGrammar() {
    var e =
        assertThrows(
            GeneratorException.class,
            () -> new GrammarReader().read(List.of(TestGrammars.resource("calc/CalcLexer.g4"))));
    assertEquals(List.of("expected one parser or combined grammar, found 0"), e.problems());
  }

  @Test
  void parserGrammarWithoutItsLexer(@TempDir Path dir) throws IOException {
    Path parser = dir.resolve("OnlyParser.g4");
    Files.writeString(parser, "parser grammar OnlyParser;\nstart : ;\n");
    var e = assertThrows(GeneratorException.class, () -> new GrammarReader().read(List.of(parser)));
    assertTrue(e.getMessage().contains("tokenVocab"), e.getMessage());
  }

  @Test
  void languageName() {
    assertEquals("Dotconfig", GrammarReader.languageName("DotconfigParser"));
    assertEquals("Parser", GrammarReader.languageName("Parser"));
    assertEquals("Let", GrammarReader.languageName("Let"));
  }

  @Test
  void importedGrammarIsPartOfTheOneImportingIt() {
    // Both files lie in src/main/antlr, and the build passes every one of them.
    GrammarModel model =
        new GrammarReader()
            .read(
                List.of(
                    TestGrammars.resource("imports/Main.g4"),
                    TestGrammars.resource("imports/Shared.g4")));
    assertEquals("Main", model.name());
    assertTrue(model.rule("item").isPresent());
  }

  @Test
  void importWithALabel(@TempDir Path dir) throws IOException {
    // import S = Shared; names the grammar Shared, like import Shared;.
    Path main =
        Files.writeString(
            dir.resolve("Labelled.g4"),
            "grammar Labelled;\nimport S = Shared;\nprog : item* EOF ;\nID : [a-z]+ ;\n");
    Path shared =
        Files.writeString(dir.resolve("Shared.g4"), "parser grammar Shared;\nitem : ID ;\n");
    GrammarModel model = new GrammarReader().read(List.of(main, shared));
    assertEquals("Labelled", model.name());
  }

  @Test
  void parserGrammarWithOneLexerAndNoTokenVocab(@TempDir Path dir) throws IOException {
    Path lexer =
        Files.writeString(dir.resolve("WordsLexer.g4"), "lexer grammar WordsLexer;\nW : 'w' ;\n");
    Path parser =
        Files.writeString(
            dir.resolve("WordsParser.g4"), "parser grammar WordsParser;\nstart : ;\n");
    assertEquals("WordsLexer", new GrammarReader().read(List.of(parser, lexer)).lexerClass());
  }

  @Test
  void parserGrammarWithTwoLexersAndNoTokenVocab(@TempDir Path dir) throws IOException {
    Path one =
        Files.writeString(dir.resolve("OneLexer.g4"), "lexer grammar OneLexer;\nW : 'w' ;\n");
    Path two =
        Files.writeString(dir.resolve("TwoLexer.g4"), "lexer grammar TwoLexer;\nV : 'v' ;\n");
    Path parser =
        Files.writeString(
            dir.resolve("WordsParser.g4"), "parser grammar WordsParser;\nstart : ;\n");
    var e =
        assertThrows(
            GeneratorException.class, () -> new GrammarReader().read(List.of(parser, one, two)));
    assertTrue(
        e.getMessage().contains("needs a tokenVocab option or one lexer grammar"), e.getMessage());
  }
}
