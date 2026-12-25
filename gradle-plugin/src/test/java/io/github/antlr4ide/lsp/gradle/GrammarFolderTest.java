package io.github.antlr4ide.lsp.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GrammarFolderTest {

  @TempDir Path dir;

  private void write(String path, String text) throws IOException {
    Files.createDirectories(dir.resolve(path).getParent());
    Files.writeString(dir.resolve(path), text);
  }

  @Test
  void findsOneFolderPerPackSorted() throws IOException {
    write("kbuild/KbuildParser.g4", "parser grammar KbuildParser;\n");
    write("kbuild/KbuildLexer.g4", "lexer grammar KbuildLexer;\n");
    write("cmdargs/CmdArgs.g4", "grammar CmdArgs;\n");
    write("empty/README.md", "no grammar here\n");
    write("Loose.g4", "grammar Loose;\n");
    // Folders named like grammars are not grammars.
    write("kbuild/Old.g4/README.md", "not a grammar\n");
    write("Folder.g4/README.md", "not a grammar\n");
    write("notes.txt", "not a grammar either\n");
    List<GrammarFolder> packs = GrammarFolder.find(dir.toFile());
    assertEquals(List.of("cmdargs", "kbuild"), packs.stream().map(GrammarFolder::name).toList());
    assertEquals(
        List.of("KbuildLexer.g4", "KbuildParser.g4"),
        packs.get(1).grammars().stream().map(File::getName).toList());
    assertEquals(
        List.of("Loose.g4"),
        GrammarFolder.loose(dir.toFile()).stream().map(File::getName).toList());
  }

  @Test
  void noFolderNoPacks() {
    assertEquals(List.of(), GrammarFolder.find(dir.resolve("missing").toFile()));
    assertEquals(List.of(), GrammarFolder.loose(dir.resolve("missing").toFile()));
  }

  @Test
  void theHeaderPackage() throws IOException {
    write("a/A.g4", "grammar A;\n@header {\n  package com.example.a;\n}\n");
    write("b/BLexer.g4", "lexer grammar BLexer;\n@lexer::header { package com.example.b; }\n");
    write("c/C.g4", "grammar C;\n@members { int packages; }\n");
    List<GrammarFolder> packs = GrammarFolder.find(dir.toFile());
    assertEquals("com.example.a", packs.get(0).headerPackage());
    assertEquals("com.example.b", packs.get(1).headerPackage());
    assertNull(packs.get(2).headerPackage());
  }

  @Test
  void namesFromTheFolder() {
    var pack = new GrammarFolder("my-lang", dir.toFile(), List.of(), null);
    assertEquals("Mylang", pack.taskName());
    assertEquals("com.example.mylang", pack.defaultPackage("com.example"));
    assertEquals("mylang", pack.defaultPackage(""));
    var digits = new GrammarFolder("42", dir.toFile(), List.of(), null);
    assertEquals("com.example.pack42", digits.defaultPackage("com.example"));
    var signs = new GrammarFolder("--", dir.toFile(), List.of(), null);
    assertEquals("Pack", signs.taskName());
    assertEquals("com.example.pack", signs.defaultPackage("com.example"));
  }
}
