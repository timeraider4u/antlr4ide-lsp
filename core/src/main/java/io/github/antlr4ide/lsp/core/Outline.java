package io.github.antlr4ide.lsp.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.stream.Collectors;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.antlr.v4.runtime.tree.TerminalNode;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.LanguagePack;

/** The outline of a document: one symbol per definition, nested as the rules are. */
public final class Outline {

    private Outline() {}

    public static List<DocumentSymbol> of(LanguagePack pack, ParseResult result, String text) {
        Map<Integer, Definition> byRule = pack.definitions().stream()
                .collect(Collectors.toMap(Definition::ruleIndex, Function.identity(), (a, b) -> a));
        if (byRule.isEmpty() || result.tree() == null) {
            return List.of();
        }
        return symbols(result.tree(), byRule, new TextPositions(text));
    }

    private static List<DocumentSymbol> symbols(ParseTree tree, Map<Integer, Definition> byRule,
            TextPositions positions) {
        var symbols = new ArrayList<DocumentSymbol>();
        for (int i = 0; i < tree.getChildCount(); i++) {
            if (!(tree.getChild(i) instanceof ParserRuleContext child)) {
                continue;
            }
            List<DocumentSymbol> nested = symbols(child, byRule, positions);
            Definition definition = byRule.get(child.getRuleIndex());
            DocumentSymbol symbol = definition == null ? null : symbol(child, definition, positions);
            if (symbol == null) {
                symbols.addAll(nested);
            } else {
                symbol.setChildren(nested);
                symbols.add(symbol);
            }
        }
        return symbols;
    }

    private static DocumentSymbol symbol(ParserRuleContext ctx, Definition definition, TextPositions positions) {
        Token nameToken = findToken(ctx, definition.nameTokenType());
        if (nameToken == null || nameToken.getTokenIndex() < 0) {
            // No name, or one the parser made up while recovering from an error.
            return null;
        }
        String name = nameToken.getText();
        Range selection = positions.range(nameToken);
        if (definition.namePattern() != null) {
            Matcher m = definition.namePattern().matcher(name);
            if (!m.find()) {
                return null;
            }
            int group = m.groupCount() > 0 ? 1 : 0;
            name = m.group(group);
            selection = new Range(positions.within(nameToken, m.start(group)), positions.within(nameToken, m.end(group)));
        }
        Token stop = ctx.getStop() != null && ctx.getStop().getTokenIndex() >= nameToken.getTokenIndex()
                && ctx.getStop().getType() != Token.EOF ? ctx.getStop() : nameToken;
        var range = new Range(positions.start(ctx.getStart()), positions.end(stop));
        return new DocumentSymbol(name, kind(definition.kind()), range, selection);
    }

    /**
     * The first token of a type inside a rule, possibly one the parser made up (token index -1).
     * The search must not skip a made-up token: the next one of that type belongs to something
     * else, such as a name used in an expression.
     */
    private static Token findToken(ParseTree tree, int type) {
        if (tree instanceof TerminalNode terminal) {
            Token token = terminal.getSymbol();
            return token.getType() == type ? token : null;
        }
        for (int i = 0; i < tree.getChildCount(); i++) {
            Token found = findToken(tree.getChild(i), type);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    static SymbolKind kind(DefinitionKind kind) {
        return switch (kind) {
            case VARIABLE -> SymbolKind.Variable;
            case CONSTANT -> SymbolKind.Constant;
            case FUNCTION -> SymbolKind.Function;
            case CLASS -> SymbolKind.Class;
            case MODULE -> SymbolKind.Module;
            case PROPERTY -> SymbolKind.Property;
            case FIELD -> SymbolKind.Field;
            case ENUM_MEMBER -> SymbolKind.EnumMember;
        };
    }
}
