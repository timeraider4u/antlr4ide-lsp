package io.github.antlr4ide.lsp.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.eclipse.lsp4j.Position;
import org.eclipse.lsp4j.Range;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;

/** Every definition and use of a name in one document, found from the pack's rules. */
public final class Symbols {

    /**
     * A name in the document: a definition or a use.
     *
     * @param name the name
     * @param range where the name stands
     * @param token the token that holds it
     * @param definition the definition rule, for a definition; otherwise null
     * @param reference the reference rule, for a use; otherwise null
     */
    public record Occurrence(String name, Range range, Token token, Definition definition, Reference reference) {

        public boolean isDefinition() {
            return definition != null;
        }

        /** Whether this use can mean that definition. */
        boolean canMean(Occurrence target) {
            return target.isDefinition() && name.equals(target.name()) && reference != null
                    && reference.accepts(target.definition().kind());
        }
    }

    /** A name found in a rule: its text, where it stands and the token that holds it. */
    record Name(String text, Range range, Token token) {}

    private final List<Occurrence> occurrences;

    private Symbols(List<Occurrence> occurrences) {
        this.occurrences = List.copyOf(occurrences);
    }

    public static Symbols of(LanguagePack pack, ParseResult result, String text) {
        Map<Integer, Definition> definitions = byRule(pack.definitions(), Definition::ruleIndex);
        Map<Integer, Reference> references = byRule(pack.references(), Reference::ruleIndex);
        var occurrences = new ArrayList<Occurrence>();
        if (result.tree() != null && !(definitions.isEmpty() && references.isEmpty())) {
            collect(result.tree(), definitions, references, new TextPositions(text), occurrences);
        }
        return new Symbols(occurrences);
    }

    private static <T> Map<Integer, T> byRule(List<T> list, Function<T, Integer> rule) {
        return list.stream().collect(Collectors.toMap(rule, Function.identity(), (a, b) -> a));
    }

    private static void collect(ParserRuleContext ctx, Map<Integer, Definition> definitions,
            Map<Integer, Reference> references, TextPositions positions, List<Occurrence> out) {
        Definition definition = definitions.get(ctx.getRuleIndex());
        if (definition != null) {
            for (Name name : names(ctx, definition.nameTokenTypes(), definition.each(), definition.namePattern(),
                    positions)) {
                out.add(new Occurrence(name.text(), name.range(), name.token(), definition, null));
            }
        }
        Reference reference = references.get(ctx.getRuleIndex());
        if (reference != null) {
            for (Name name : names(ctx, reference.nameTokenTypes(), reference.each(), null, positions)) {
                out.add(new Occurrence(name.text(), name.range(), name.token(), null, reference));
            }
        }
        for (int i = 0; i < ctx.getChildCount(); i++) {
            if (ctx.getChild(i) instanceof ParserRuleContext child) {
                collect(child, definitions, references, positions, out);
            }
        }
    }

    /**
     * The names in a rule: the first token of one of the types, or every such token. A token the
     * parser made up while recovering is no name; the search must not go on past it, because the
     * next token of that type belongs to something else.
     */
    static List<Name> names(ParserRuleContext ctx, Set<Integer> types, boolean each, Pattern pattern,
            TextPositions positions) {
        var tokens = new ArrayList<Token>();
        findTokens(ctx, types, each, tokens);
        var names = new ArrayList<Name>();
        for (Token token : tokens) {
            if (token.getTokenIndex() < 0) {
                continue;
            }
            if (pattern == null) {
                names.add(new Name(token.getText(), positions.range(token), token));
                continue;
            }
            Matcher m = pattern.matcher(token.getText());
            if (m.find()) {
                int group = m.groupCount() > 0 ? 1 : 0;
                var range = new Range(positions.within(token, m.start(group)), positions.within(token, m.end(group)));
                names.add(new Name(m.group(group), range, token));
            }
        }
        return names;
    }

    private static boolean findTokens(ParseTree tree, Set<Integer> types, boolean each, List<Token> out) {
        if (tree instanceof TerminalNode terminal) {
            if (types.contains(terminal.getSymbol().getType())) {
                out.add(terminal.getSymbol());
                return !each;
            }
            return false;
        }
        for (int i = 0; i < tree.getChildCount(); i++) {
            if (findTokens(tree.getChild(i), types, each, out)) {
                return true;
            }
        }
        return false;
    }

    public List<Occurrence> all() {
        return occurrences;
    }

    public List<Occurrence> definitions() {
        return occurrences.stream().filter(Occurrence::isDefinition).toList();
    }

    /** The name at a position, including the position just after its last character. */
    public Optional<Occurrence> at(Position position) {
        return occurrences.stream().filter(o -> contains(o.range(), position)).findFirst();
    }

    public List<Occurrence> named(String name) {
        return occurrences.stream().filter(o -> o.name().equals(name)).toList();
    }

    /** The definitions a name at some place means: itself for a definition, those it can mean for a use. */
    public List<Occurrence> definitionsOf(Occurrence occurrence) {
        if (occurrence.isDefinition()) {
            return List.of(occurrence);
        }
        return occurrences.stream().filter(occurrence::canMean).toList();
    }

    /**
     * Every occurrence that belongs with this one, in document order: its definitions and the
     * uses that can mean them. A use without a definition belongs with the uses of the same name
     * through the same kind of reference, so a name defined in another file can still be renamed.
     */
    public List<Occurrence> related(Occurrence occurrence) {
        List<Occurrence> definitions = definitionsOf(occurrence);
        if (definitions.isEmpty()) {
            return occurrences.stream()
                    .filter(o -> !o.isDefinition() && o.name().equals(occurrence.name())
                            && o.reference().equals(occurrence.reference()))
                    .toList();
        }
        return occurrences.stream()
                .filter(o -> definitions.contains(o) || definitions.stream().anyMatch(o::canMean)
                        || (o.isDefinition() && o.name().equals(occurrence.name())
                                && definitions.stream().anyMatch(d -> d.definition().kind() == o.definition().kind())))
                .toList();
    }

    private static boolean contains(Range range, Position p) {
        return compare(range.getStart(), p) <= 0 && compare(p, range.getEnd()) <= 0;
    }

    static int compare(Position a, Position b) {
        return a.getLine() != b.getLine() ? Integer.compare(a.getLine(), b.getLine())
                : Integer.compare(a.getCharacter(), b.getCharacter());
    }
}
