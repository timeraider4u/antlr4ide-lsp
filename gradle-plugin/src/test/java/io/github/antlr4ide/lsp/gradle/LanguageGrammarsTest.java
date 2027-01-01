package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.testfixtures.ProjectBuilder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LanguageGrammarsTest {

  @TempDir Path dir;

  /** Writes a file below src/main/antlr. */
  private File write(String path, String text) throws IOException {
    Path file = dir.resolve(LanguageGrammars.GRAMMARS).resolve(path);
    Files.createDirectories(file.getParent());
    return Files.writeString(file, text).toFile();
  }

  /** The grammars of an entry named {@code name} with this grammar, or none if {@code null}. */
  private LanguageGrammars grammars(String name, String grammar) {
    Project project = ProjectBuilder.builder().withProjectDir(dir.toFile()).build();
    Language language = project.getObjects().domainObjectContainer(Language.class).create(name);
    if (grammar != null) {
      language.getGrammar().set(grammar);
    }
    return LanguageGrammars.of(project, language);
  }

  @Test
  void aCombinedGrammarAlone() throws IOException {
    File grammar = write("calc/Calc.g4", "grammar Calc;\n@header {\n  package com.example.a;\n}\n");
    // Other grammars in the folder are not the language's.
    write("calc/Other.g4", "grammar Other;\n");
    LanguageGrammars grammars = grammars("calc", "calc/Calc.g4");
    assertEquals(List.of(grammar), grammars.files());
    assertNull(grammars.lexer());
    assertEquals("com.example.a", grammars.headerPackage());
  }

  @Test
  void theLexerThatTheTokenVocabNames() throws IOException {
    File parser =
        write(
            "kbuild/KbuildParser.g4",
            """
            parser grammar KbuildParser;

            options {
              superClass = Base;
              tokenVocab = KbuildLexer;
            }
            """);
    File lexer =
        write(
            "kbuild/KbuildLexer.g4",
            "lexer grammar KbuildLexer;\n@lexer::header { package com.example.b; }\n");
    write("kbuild/OldLexer.g4", "lexer grammar OldLexer;\n");
    LanguageGrammars grammars = grammars("kbuild", "kbuild/KbuildParser.g4");
    assertEquals(List.of(parser, lexer), grammars.files());
    // The lexer's @header sets the package when the parser's does not.
    assertEquals("com.example.b", grammars.headerPackage());
  }

  @Test
  void noHeaderPackage() throws IOException {
    write("c/C.g4", "grammar C;\n@members { int packages; }\n");
    assertNull(grammars("c", "c/C.g4").headerPackage());
  }

  @Test
  void problems() throws IOException {
    assertEquals(
        "antlr4ide.languages.x: grammar is not set",
        assertThrows(GradleException.class, () -> grammars("x", null)).getMessage());
    assertEquals(
        "antlr4ide.languages.x: the grammar x/X.g4 does not exist in src/main/antlr/",
        assertThrows(GradleException.class, () -> grammars("x", "x/X.g4")).getMessage());
    write("y/YParser.g4", "parser grammar YParser;\noptions { tokenVocab = YLexer; }\n");
    assertEquals(
        "antlr4ide.languages.y: YParser.g4 takes its tokens from YLexer, but there is no"
            + " YLexer.g4 next to it",
        assertThrows(GradleException.class, () -> grammars("y", "y/YParser.g4")).getMessage());
  }

  @Test
  void anUnreadableGrammarFails() {
    assertThrows(UncheckedIOException.class, () -> LanguageGrammars.read(dir.toFile()));
  }

  @Test
  void namesFromTheId() {
    assertEquals("Mylang", LanguageGrammars.taskName("my-lang"));
    assertEquals("com.example.mylang", LanguageGrammars.defaultPackage("my-lang", "com.example"));
    assertEquals("mylang", LanguageGrammars.defaultPackage("my-lang", ""));
    assertEquals("com.example.pack42", LanguageGrammars.defaultPackage("42", "com.example"));
    assertEquals("Pack", LanguageGrammars.taskName("--"));
    assertEquals("com.example.pack", LanguageGrammars.defaultPackage("--", "com.example"));
  }
}
