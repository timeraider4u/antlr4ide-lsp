package io.github.antlr4ide.lsp.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;
import org.eclipse.lsp4j.DocumentSymbol;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.SymbolKind;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.LanguagePack;

/**
 * The outline of a document: one symbol per definition, nested as the rules are. A definition
 * with {@link Definition#eachName()} gives one symbol per name, without children.
 */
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
            if (definition == null) {
                symbols.addAll(nested);
                continue;
            }
            var names = Symbols.names(child, definition.nameTokenTypes(), definition.each(),
                    definition.namePattern(), positions);
            if (definition.each()) {
                for (Symbols.Name name : names) {
                    symbols.add(new DocumentSymbol(name.text(), kind(definition.kind()), name.range(), name.range()));
                }
                symbols.addAll(nested);
            } else if (names.isEmpty()) {
                symbols.addAll(nested);
            } else {
                Symbols.Name name = names.getFirst();
                Token stop = child.getStop() != null && child.getStop().getTokenIndex() >= name.token().getTokenIndex()
                        && child.getStop().getType() != Token.EOF ? child.getStop() : name.token();
                var range = new Range(positions.start(child.getStart()), positions.end(stop));
                var symbol = new DocumentSymbol(name.text(), kind(definition.kind()), range, name.range());
                symbol.setChildren(nested);
                symbols.add(symbol);
            }
        }
        return symbols;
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
