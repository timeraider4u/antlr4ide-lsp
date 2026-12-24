// Tokens of a Linux kernel Kbuild file (Makefile syntax), ported from kefax's Kbuild.xtext.
lexer grammar KbuildLexer;

@header {
package at.jku.weiner.kefax.kbuild;
}

COMMENT      : '#' ~[\r\n]* -> channel(HIDDEN) ;
// A backslash at the end of a line continues it; the next line's indentation goes with it.
CONTINUATION : '\\' '\r'? '\n' [ \t]* -> channel(HIDDEN) ;
NEWLINE      : '\r'? '\n' ;
// A tab at the start of a line starts a recipe line or an indented line in ifeq; elsewhere tabs
// are spaces.
INDENT       : {getCharPositionInLine() == 0}? '\t' [ \t]* ;
WS           : [ \t]+ -> channel(HIDDEN) ;

// Keywords come before SYMBOL: a word of the same length is the keyword.
OBJ_Y   : 'obj-y' ;
OBJ_M   : 'obj-m' ;
OBJ     : 'obj-' ;
IFEQ    : 'ifeq' ;
IFNEQ   : 'ifneq' ;
IFNDEF  : 'ifndef' ;
ELSE    : 'else' ;
ENDIF   : 'endif' ;
Y       : 'y' ;
M       : 'm' ;
// The whole line: include $(srctree)/arch/$(SRCARCH)/Makefile
INCLUDE : 'include' [ \t] ~[\r\n]* ;

SYMBOL     : [A-Za-z0-9_.@-]+ ;
STRING     : '"' (ESC | ~["\\\r\n])* '"' ;
SHELL_CHAR : [<>|&] ;
DOLLAR     : '$' ;
LPAREN     : '(' ;
RPAREN     : ')' ;
PLUS       : '+' ;
COLON      : ':' ;
EQ         : '=' ;
SLASH      : '/' ;
COMMA      : ',' ;
SEMICOLON  : ';' ;
// Anything else reaches the parser, which reports it.
ERROR      : . ;

fragment ESC : '\\' [btnfr"\\$] ;
