package io.github.antlr4ide.lsp.gradle;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One pack of a language project: a sub-folder of {@code src/main/antlr} with its {@code .g4}
 * grammars and config file.
 *
 * @param name the folder's name, such as {@code kbuild}
 * @param folder the folder
 * @param grammars its {@code .g4} files, sorted
 * @param headerPackage the Java package a grammar's {@code @header} sets, or {@code null}
 */
record GrammarFolder(String name, File folder, List<File> grammars, String headerPackage) {

  private static final Pattern HEADER_PACKAGE =
      Pattern.compile("@(?:\\w+::)?header\\s*\\{[^}]*?\\bpackage\\s+([\\w.]+)\\s*;");

  GrammarFolder {
    grammars = List.copyOf(grammars);
  }

  /** The sub-folders of {@code antlrDir} that hold a grammar, sorted by name. */
  static List<GrammarFolder> find(File antlrDir) {
    File[] folders = antlrDir.listFiles(File::isDirectory);
    if (folders == null) {
      return List.of();
    }
    Arrays.sort(folders);
    var packs = new ArrayList<GrammarFolder>();
    for (File folder : folders) {
      File[] grammars = folder.listFiles(f -> f.isFile() && f.getName().endsWith(".g4"));
      if (grammars != null && grammars.length > 0) {
        Arrays.sort(grammars);
        packs.add(new GrammarFolder(folder.getName(), folder, List.of(grammars), header(grammars)));
      }
    }
    return List.copyOf(packs);
  }

  /** The {@code .g4} files right in {@code antlrDir}, which belong in a pack's folder. */
  static List<File> loose(File antlrDir) {
    File[] grammars = antlrDir.listFiles(f -> f.isFile() && f.getName().endsWith(".g4"));
    return grammars == null ? List.of() : List.of(grammars);
  }

  private static String header(File[] grammars) {
    for (File grammar : grammars) {
      try {
        Matcher matcher = HEADER_PACKAGE.matcher(Files.readString(grammar.toPath()));
        if (matcher.find()) {
          return matcher.group(1);
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return null;
  }

  /** {@code Kbuild} for {@code kbuild}: the part of the pack's task names. */
  String taskName() {
    String word = name.replaceAll("[^A-Za-z0-9]", "");
    return word.isEmpty()
        ? "Pack"
        : word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
  }

  /**
   * The pack's Java package when no grammar sets one: the project's group and the folder's name,
   * such as {@code at.jku.weiner.kefax.kbuild}.
   */
  String defaultPackage(String group) {
    String word = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    if (word.isEmpty() || !Character.isLetter(word.charAt(0))) {
      word = "pack" + word;
    }
    return group.isEmpty() ? word : group + "." + word;
  }
}
