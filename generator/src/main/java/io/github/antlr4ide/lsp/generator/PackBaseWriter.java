package io.github.antlr4ide.lsp.generator;

import io.github.antlr4ide.lsp.pack.DefinitionKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Writes {@code <Name>PackBase}: every value of the resolved config, baked in as Java. It is
 * replaced on every run; custom code goes into {@code <Name>Pack}, which extends it. The layout is
 * in {@code pack-base.stg}; this class only computes the Java names and quotes the strings.
 */
final class PackBaseWriter {

  private final GrammarModel model;
  private final ResolvedPack pack;

  private PackBaseWriter(GrammarModel model, ResolvedPack pack) {
    this.model = model;
    this.pack = pack;
  }

  /** The base class's simple name, such as {@code DotconfigPackBase}. */
  static String baseClassName(ResolvedPack pack) {
    return JavaNames.className(pack.id()) + "PackBase";
  }

  /** The pack class's simple name, such as {@code DotconfigPack}. */
  static String packClassName(ResolvedPack pack) {
    return JavaNames.className(pack.id()) + "Pack";
  }

  static String write(GrammarModel model, ResolvedPack pack, String packageName, String source) {
    return new PackBaseWriter(model, pack).write(packageName, source);
  }

  private String write(String packageName, String source) {
    var attributes = new LinkedHashMap<String, Object>();
    attributes.put("source", source);
    attributes.put("packageName", packageName);
    attributes.put("packClass", packClassName(pack));
    attributes.put("baseClass", baseClassName(pack));
    attributes.put("id", JavaNames.quote(pack.id()));
    attributes.put("filePatterns", quoted(pack.filePatterns()));
    attributes.put("lexer", model.lexerClass());
    attributes.put("parser", model.parserClass());
    attributes.put("startRule", JavaNames.quote(pack.startRule()));
    attributes.put("highlights", highlights());
    attributes.put("definitions", definitions());
    attributes.put("references", references());
    attributes.put("triggers", quoted(pack.completionTriggerCharacters()));
    return Templates.render("pack-base.stg", "packBase", attributes);
  }

  /** {@code Map.entry(token, Highlight.highlight)} in the template. */
  record HighlightEntry(String token, String highlight) {}

  /** A {@code new Definition(...)}; {@code pattern} is quoted, or null for none. */
  record DefinitionEntry(
      String rule, List<String> tokens, String kind, String pattern, boolean each) {}

  /** A {@code new Reference(...)}. */
  record ReferenceEntry(String rule, List<String> tokens, boolean each, List<String> kinds) {}

  private List<HighlightEntry> highlights() {
    var entries = new ArrayList<HighlightEntry>();
    pack.highlights()
        .forEach((token, highlight) ->
            entries.add(new HighlightEntry(tokenConstant(token.name()), highlight.name())));
    return entries;
  }

  private List<DefinitionEntry> definitions() {
    return pack.definitions().stream()
        .map(d ->
            new DefinitionEntry(
                ruleConstant(d.rule()),
                tokenConstants(d.names()),
                d.kind().name(),
                d.namePattern() == null ? null : JavaNames.quote(d.namePattern()),
                d.each()))
        .toList();
  }

  private List<ReferenceEntry> references() {
    return pack.references().stream()
        .map(r ->
            new ReferenceEntry(
                ruleConstant(r.rule()),
                tokenConstants(r.names()),
                r.each(),
                r.to().stream().map(DefinitionKind::name).toList()))
        .toList();
  }

  private List<String> tokenConstants(List<String> names) {
    return names.stream().map(this::tokenConstant).toList();
  }

  private String tokenConstant(String tokenName) {
    // The parser declares every token type, also those of a parser grammar's tokens {} block.
    return model.parserClass() + "." + tokenName;
  }

  private String ruleConstant(String rule) {
    return model.parserClass() + ".RULE_" + rule;
  }

  private static List<String> quoted(List<String> values) {
    return values.stream().map(JavaNames::quote).toList();
  }
}
