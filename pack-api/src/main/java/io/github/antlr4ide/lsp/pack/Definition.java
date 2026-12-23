package io.github.antlr4ide.lsp.pack;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * A parser rule that defines a name. Outline, go to definition, find references and rename
 * follow from these and from {@link Reference}s.
 *
 * <p>The name is the first token inside the rule whose type is one of {@code nameTokenTypes}.
 * With {@link #eachName()}, every such token is a name of its own, as in
 * {@code tokens { A, B, C }}. If the token holds more than the name, such as
 * {@code # CONFIG_FOO is not set}, {@code namePattern} picks the name out: its first group, or
 * the whole match if it has none.
 *
 * @param ruleIndex the rule, for example {@code DotconfigParser.RULE_assignment}
 * @param nameTokenTypes the token types that hold the name, for example {@code DotconfigLexer.NAME}
 * @param kind what the rule defines
 * @param namePattern picks the name out of the token's text, or {@code null} for the whole text
 * @param each whether every name token in the rule is a name of its own
 */
public record Definition(int ruleIndex, Set<Integer> nameTokenTypes, DefinitionKind kind, Pattern namePattern,
        boolean each) {

    public Definition {
        Objects.requireNonNull(kind, "kind");
        nameTokenTypes = Set.copyOf(nameTokenTypes);
        if (nameTokenTypes.isEmpty()) {
            throw new IllegalArgumentException("a definition needs at least one name token type");
        }
    }

    public Definition(int ruleIndex, int nameTokenType, DefinitionKind kind) {
        this(ruleIndex, Set.of(nameTokenType), kind, null, false);
    }

    public Definition(int ruleIndex, int nameTokenType, DefinitionKind kind, Pattern namePattern) {
        this(ruleIndex, Set.of(nameTokenType), kind, namePattern, false);
    }

    /** A rule whose name may be any of several token types, such as an upper- or lower-case identifier. */
    public static Definition of(int ruleIndex, DefinitionKind kind, int... nameTokenTypes) {
        return new Definition(ruleIndex, toSet(nameTokenTypes), kind, null, false);
    }

    /** The same definition, with every name token in the rule a name of its own. */
    public Definition eachName() {
        return new Definition(ruleIndex, nameTokenTypes, kind, namePattern, true);
    }

    static Set<Integer> toSet(int... types) {
        return Arrays.stream(types).boxed().collect(Collectors.toUnmodifiableSet());
    }
}
