package io.github.antlr4ide.lsp.pack;

import java.util.Arrays;
import java.util.Set;

/**
 * A parser rule that uses a name defined elsewhere, such as a rule reference in a grammar.
 * Uses and {@link Definition}s with the same text belong together: go to definition, find
 * references and rename follow from that. Completion also offers the defined names wherever the
 * grammar expects such a rule.
 *
 * <p>The name is the first token inside the rule whose type is one of {@code nameTokenTypes};
 * with {@link #eachName()}, every such token is a use of its own. {@link #to} limits which
 * definitions a use can mean, for example only lexer rules for a token reference in a grammar,
 * not the grammar's name or a mode, although all three are upper-case identifiers.
 *
 * @param ruleIndex the rule, for example {@code ANTLRv4Parser.RULE_ruleref}
 * @param nameTokenTypes the token types that hold the name
 * @param each whether every name token in the rule is a use of its own
 * @param kinds the kinds of definition a use can mean; empty for any
 */
public record Reference(int ruleIndex, Set<Integer> nameTokenTypes, boolean each, Set<DefinitionKind> kinds) {

    public Reference {
        nameTokenTypes = Set.copyOf(nameTokenTypes);
        kinds = Set.copyOf(kinds);
        if (nameTokenTypes.isEmpty()) {
            throw new IllegalArgumentException("a reference needs at least one name token type");
        }
    }

    public static Reference of(int ruleIndex, int... nameTokenTypes) {
        return new Reference(ruleIndex, Definition.toSet(nameTokenTypes), false, Set.of());
    }

    /** The same reference, with every name token in the rule a use of its own. */
    public Reference eachName() {
        return new Reference(ruleIndex, nameTokenTypes, true, kinds);
    }

    /** The same reference, meaning only definitions of these kinds. */
    public Reference to(DefinitionKind... kinds) {
        return new Reference(ruleIndex, nameTokenTypes, each, Set.copyOf(Arrays.asList(kinds)));
    }

    /** Whether a use can mean a definition of this kind. */
    public boolean accepts(DefinitionKind kind) {
        return kinds.isEmpty() || kinds.contains(kind);
    }
}
