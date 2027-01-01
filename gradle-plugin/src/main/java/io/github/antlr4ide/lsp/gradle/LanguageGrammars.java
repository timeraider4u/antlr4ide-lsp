package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;
import org.gradle.api.Project;

/**
 * A language's grammars: the parser or combined grammar its entry names in {@code src/main/antlr},
 * and the lexer grammar that the parser's {@code tokenVocab} names, in the same folder (decision
 * 44).
 *
 * @param name the language id, such as {@code kbuild}
 * @param parser the parser or combined grammar
 * @param lexer the separate lexer grammar, or {@code null}
 * @param headerPackage the Java package a grammar's {@code @header} sets, or {@code null}
 */
record LanguageGrammars(String name, File parser, File lexer, String headerPackage) {

  private static final Pattern HEADER_PACKAGE =
      Pattern.compile("@(?:\\w+::)?header\\s*\\{[^}]*?\\bpackage\\s+([\\w.]+)\\s*;");
  private static final Pattern TOKEN_VOCAB =
      Pattern.compile("\\boptions\\s*\\{[^}]*?\\btokenVocab\\s*=\\s*(\\w+)\\s*;");

  /** The folder that an entry's {@code grammar} is relative to. */
  static final String GRAMMARS = "src/main/antlr";

  /**
   * Reads the entry's grammar, and its lexer grammar if it names one.
   *
   * @throws GradleException if the grammar is not set or a grammar file is missing
   */
  static LanguageGrammars of(Project project, Language language) {
    String entry = "antlr4ide.languages." + language.getName();
    if (!language.getGrammar().isPresent()) {
      throw new GradleException(entry + ": grammar is not set");
    }
    String grammar = language.getGrammar().get();
    File parser = new File(project.file(GRAMMARS), grammar);
    if (!parser.isFile()) {
      throw new GradleException(
          entry + ": the grammar " + grammar + " does not exist in " + GRAMMARS + "/");
    }
    String parserText = read(parser);
    File lexer = null;
    String lexerText = "";
    Matcher vocab = TOKEN_VOCAB.matcher(parserText);
    if (vocab.find()) {
      lexer = new File(parser.getParentFile(), vocab.group(1) + ".g4");
      if (!lexer.isFile()) {
        throw new GradleException(
            entry
                + ": "
                + parser.getName()
                + " takes its tokens from "
                + vocab.group(1)
                + ", but there is no "
                + lexer.getName()
                + " next to it");
      }
      lexerText = read(lexer);
    }
    String headerPackage = header(parserText);
    return new LanguageGrammars(
        language.getName(),
        parser,
        lexer,
        headerPackage != null ? headerPackage : header(lexerText));
  }

  static String read(File grammar) {
    try {
      return Files.readString(grammar.toPath());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String header(String grammar) {
    Matcher matcher = HEADER_PACKAGE.matcher(grammar);
    return matcher.find() ? matcher.group(1) : null;
  }

  /** The grammar files: the parser grammar, then the lexer grammar if there is one. */
  List<File> files() {
    var files = new ArrayList<File>();
    files.add(parser);
    if (lexer != null) {
      files.add(lexer);
    }
    return List.copyOf(files);
  }

  /** {@code Kbuild} for {@code kbuild}: the part of the language's task names. */
  static String taskName(String name) {
    String word = name.replaceAll("[^A-Za-z0-9]", "");
    return word.isEmpty()
        ? "Pack"
        : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
  }

  /**
   * The pack's Java package when no grammar sets one: the project's group and the language id, such
   * as {@code at.jku.weiner.kefax.kbuild}.
   */
  static String defaultPackage(String name, String group) {
    String word = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    if (word.isEmpty() || !Character.isLetter(word.charAt(0))) {
      word = "pack" + word;
    }
    return group.isEmpty() ? word : group + "." + word;
  }
}
