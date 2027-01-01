package io.github.antlr4ide.lsp.generator;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A pack's own settings files, {@code highlighting.json} and {@code navigation.json} in {@code
 * src/main/antlr4ide/<id>/}, as written, before they are checked against the grammar. A file that
 * is there replaces the guesses completely; nothing is merged. A missing file is {@code null} here,
 * and the pack then uses the guesses.
 *
 * @param highlighting token name or literal to a highlight, or {@code null} without the file
 * @param navigation the rules that define and use names, or {@code null} without the file
 */
public record PackSettings(Highlighting highlighting, Navigation navigation) {

  /** The name of the highlighting file. */
  public static final String HIGHLIGHTING = "highlighting.json";

  /** The name of the navigation file. */
  public static final String NAVIGATION = "navigation.json";

  /** No settings files: the pack uses the guesses. */
  public static final PackSettings NONE = new PackSettings(null, null);

  /**
   * The highlighting file.
   *
   * @param source the file, for messages
   * @param highlights token name or literal to a highlight name, in file order
   */
  public record Highlighting(String source, Map<String, String> highlights) {

    public Highlighting {
      // In file order, so that problems are reported in that order.
      highlights = Collections.unmodifiableMap(new LinkedHashMap<>(highlights));
    }
  }

  /**
   * The navigation file.
   *
   * @param source the file, for messages
   * @param definitions the rules that define names
   * @param references the rules that use names
   */
  public record Navigation(
      String source, List<DefinitionConfig> definitions, List<ReferenceConfig> references) {

    public Navigation {
      definitions = List.copyOf(definitions);
      references = List.copyOf(references);
    }
  }

  /**
   * A rule that defines a name.
   *
   * @param rule the parser rule
   * @param names the token names that hold the name
   * @param kind the definition kind, in lower case, such as {@code function}
   * @param namePattern picks the name out of the token's text, or {@code null}
   * @param each whether every name token in the rule is a name of its own
   */
  public record DefinitionConfig(
      String rule, List<String> names, String kind, String namePattern, boolean each) {

    public DefinitionConfig {
      names = List.copyOf(names);
    }
  }

  /**
   * A rule that uses a name.
   *
   * @param rule the parser rule
   * @param names the token names that hold the name
   * @param each whether every name token in the rule is a use of its own
   * @param to the definition kinds a use can mean, in lower case; empty for any
   */
  public record ReferenceConfig(String rule, List<String> names, boolean each, List<String> to) {

    public ReferenceConfig {
      names = List.copyOf(names);
      to = List.copyOf(to);
    }
  }
}
