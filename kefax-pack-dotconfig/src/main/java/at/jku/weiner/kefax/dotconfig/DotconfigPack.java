package at.jku.weiner.kefax.dotconfig;

import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.COMMENT;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.EQ;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.HEX;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.INT;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.M;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.N;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.NAME;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.NOT_SET;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.STRING;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.VALUE_COMMENT;
import static at.jku.weiner.kefax.dotconfig.DotconfigLexer.Y;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;

/** Linux kernel configuration files: {@code .config}, {@code defconfig} and {@code /boot/config-*}. */
public final class DotconfigPack implements LanguagePack {

    private static final Pattern NOT_SET_NAME = Pattern.compile("#\\s*(\\w+) is not set");

    @Override
    public String id() {
        return "dotconfig";
    }

    @Override
    public List<String> filePatterns() {
        return List.of(".config", ".config.old", "defconfig", "*_defconfig", "config-[0-9]*");
    }

    @Override
    public Lexer createLexer(CharStream input) {
        return new DotconfigLexer(input);
    }

    @Override
    public Parser createParser(TokenStream tokens) {
        return new DotconfigParser(tokens);
    }

    @Override
    public String startRule() {
        return "file";
    }

    @Override
    public Map<Integer, Highlight> highlights() {
        return Map.ofEntries(
                Map.entry(NAME, Highlight.NAME),
                Map.entry(EQ, Highlight.OPERATOR),
                Map.entry(Y, Highlight.KEYWORD),
                Map.entry(N, Highlight.KEYWORD),
                Map.entry(M, Highlight.KEYWORD),
                Map.entry(HEX, Highlight.NUMBER),
                Map.entry(INT, Highlight.NUMBER),
                Map.entry(STRING, Highlight.STRING),
                Map.entry(NOT_SET, Highlight.COMMENT),
                Map.entry(COMMENT, Highlight.COMMENT),
                Map.entry(VALUE_COMMENT, Highlight.COMMENT));
    }

    @Override
    public List<Definition> definitions() {
        return List.of(
                new Definition(DotconfigParser.RULE_assignment, NAME, DefinitionKind.CONSTANT),
                new Definition(DotconfigParser.RULE_notSet, NOT_SET, DefinitionKind.CONSTANT, NOT_SET_NAME));
    }

    /** Values are offered right after the '='. */
    @Override
    public List<String> completionTriggerCharacters() {
        return List.of("=");
    }
}
