parser grammar ExtraParser;

options { tokenVocab = ExtraLexer; }

// A token only the parser declares: the lexer class has no constant for it.
tokens { EXTRA }

prog : ID* EOF ;
