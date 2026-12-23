package io.github.antlr4ide.lsp.pack.antlr4;

import static io.github.antlr4ide.lsp.pack.antlr4.ANTLRv4Lexer.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Parser;
import org.antlr.v4.runtime.TokenStream;

import io.github.antlr4ide.lsp.pack.Definition;
import io.github.antlr4ide.lsp.pack.DefinitionKind;
import io.github.antlr4ide.lsp.pack.Highlight;
import io.github.antlr4ide.lsp.pack.LanguagePack;
import io.github.antlr4ide.lsp.pack.Reference;

/** ANTLR 4 grammar files, with the official grammar from grammars-v4. */
public final class Antlr4Pack implements LanguagePack {

    @Override
    public String id() {
        return "antlr4";
    }

    @Override
    public List<String> filePatterns() {
        return List.of("*.g4");
    }

    @Override
    public Lexer createLexer(CharStream input) {
        return new ANTLRv4Lexer(input);
    }

    @Override
    public Parser createParser(TokenStream tokens) {
        return new ANTLRv4Parser(tokens);
    }

    @Override
    public String startRule() {
        return "grammarSpec";
    }

    @Override
    public Map<Integer, Highlight> highlights() {
        var table = new HashMap<Integer, Highlight>();
        for (int keyword : new int[] {OPTIONS, TOKENS, CHANNELS, IMPORT, FRAGMENT, LEXER, PARSER, GRAMMAR,
                PROTECTED, PUBLIC, PRIVATE, RETURNS, LOCALS, THROWS, CATCH, FINALLY, MODE}) {
            table.put(keyword, Highlight.KEYWORD);
        }
        table.put(RULE_REF, Highlight.FUNCTION);
        table.put(TOKEN_REF, Highlight.TYPE);
        for (int string : new int[] {STRING_LITERAL, UNTERMINATED_STRING_LITERAL, LEXER_CHAR_SET}) {
            table.put(string, Highlight.STRING);
        }
        table.put(INT, Highlight.NUMBER);
        for (int comment : new int[] {DOC_COMMENT, BLOCK_COMMENT, LINE_COMMENT}) {
            table.put(comment, Highlight.COMMENT);
        }
        for (int operator : new int[] {COLON, COLONCOLON, OR, RARROW, QUESTION, STAR, PLUS, PLUS_ASSIGN, ASSIGN,
                RANGE, NOT, POUND, AT, DOLLAR}) {
            table.put(operator, Highlight.OPERATOR);
        }
        return table;
    }

    @Override
    public List<Definition> definitions() {
        return List.of(
                Definition.of(ANTLRv4Parser.RULE_grammarDecl, DefinitionKind.MODULE, RULE_REF, TOKEN_REF),
                new Definition(ANTLRv4Parser.RULE_parserRuleSpec, RULE_REF, DefinitionKind.FUNCTION),
                new Definition(ANTLRv4Parser.RULE_lexerRuleSpec, TOKEN_REF, DefinitionKind.CONSTANT),
                Definition.of(ANTLRv4Parser.RULE_modeSpec, DefinitionKind.CLASS, RULE_REF, TOKEN_REF),
                Definition.of(ANTLRv4Parser.RULE_tokensSpec, DefinitionKind.CONSTANT, RULE_REF, TOKEN_REF).eachName(),
                Definition.of(ANTLRv4Parser.RULE_channelsSpec, DefinitionKind.ENUM_MEMBER, RULE_REF, TOKEN_REF)
                        .eachName());
    }

    @Override
    public List<Reference> references() {
        return List.of(
                Reference.of(ANTLRv4Parser.RULE_ruleref, RULE_REF).to(DefinitionKind.FUNCTION),
                Reference.of(ANTLRv4Parser.RULE_terminalDef, TOKEN_REF).to(DefinitionKind.CONSTANT),
                // -> type(X), pushMode(M), channel(C)
                Reference.of(ANTLRv4Parser.RULE_lexerCommandExpr, RULE_REF, TOKEN_REF)
                        .to(DefinitionKind.CONSTANT, DefinitionKind.CLASS, DefinitionKind.ENUM_MEMBER));
    }
}
