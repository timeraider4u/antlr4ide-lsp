// Tokens of a Linux kernel .config file, ported from kefax's Dotconfig.xtext.
lexer grammar DotconfigLexer;

@header {
package at.jku.weiner.kefax.dotconfig;
}

// "# CONFIG_FOO is not set" sets a symbol to n. It is longer than or as long as COMMENT
// on the same line, and comes first, so it wins.
NOT_SET : '#' [ \t]* NAME_CHAR+ ' is not set' ;
COMMENT : '#' ~[\r\n]* -> channel(HIDDEN) ;
NAME    : NAME_CHAR+ ;
EQ      : '=' -> pushMode(VALUE) ;
NEWLINE : '\r'? '\n' ;
WS      : [ \t]+ -> channel(HIDDEN) ;
// Anything else reaches the parser, which reports it.
ERROR   : . ;

fragment NAME_CHAR : [A-Za-z0-9_] ;

// After '=' until the end of the line: y, n and m here are values, not names.
mode VALUE;

Y      : 'y' ;
N      : 'n' ;
M      : 'm' ;
HEX    : '0' [xX] [0-9a-fA-F]+ ;
INT    : '-'? [0-9]+ ;
STRING : '"' (ESC | ~["\\\r\n])* '"'
       | '\'' (ESC | ~['\\\r\n])* '\''
       ;
VALUE_WS      : [ \t]+ -> channel(HIDDEN) ;
VALUE_COMMENT : '#' ~[\r\n]* -> channel(HIDDEN) ;
VALUE_NEWLINE : '\r'? '\n' -> type(NEWLINE), popMode ;
// A longer word such as "yes" or an unterminated string; the parser reports it.
VALUE_ERROR   : ~[ \t\r\n]+ ;

fragment ESC : '\\' . ;
