package io.github.antlr4ide.lsp.pack;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A parser rule that defines a name. Outline, go to definition and find references follow
 * from these.
 *
 * <p>The name is the first token of type {@code nameTokenType} inside the rule. If that token
 * holds more than the name, such as {@code # CONFIG_FOO is not set}, {@code namePattern}
 * picks the name out: its first group, or the whole match if it has none.
 *
 * @param ruleIndex the rule, for example {@code DotconfigParser.RULE_assignment}
 * @param nameTokenType the token that holds the name, for example {@code DotconfigLexer.NAME}
 * @param kind what the rule defines
 * @param namePattern picks the name out of the token's text, or {@code null} for the whole text
 */
public record Definition(int ruleIndex, int nameTokenType, DefinitionKind kind, Pattern namePattern) {

    public Definition {
        Objects.requireNonNull(kind, "kind");
    }

    public Definition(int ruleIndex, int nameTokenType, DefinitionKind kind) {
        this(ruleIndex, nameTokenType, kind, null);
    }
}
