// Tokens of a kernel build .cmd file (the compiler command line of each object file), ported
// from kefax's CmdArgs.xtext. Spaces separate the arguments, so WS reaches the parser.
lexer grammar CmdArgsLexer;

@header {
package at.jku.weiner.kefax.cmdargs;
}

COLON     : ':' ;
MINUS     : '-' ;
ASSIGN    : '=' ;
LPAREN    : '(' ;
RPAREN    : ')' ;
COMMA     : ',' ;
DOLLAR    : '$' ;

// -D, -I, -o and -x come right before their value; -DFOO is KW_DEFINE then FOO.
KW_DEFINE   : '-D' ;
KW_INCDIR   : '-I' ;
KW_OUTPUT   : '-o' ;
KW_LANG     : '-x' ;
KW_NOSTDINC : 'nostdinc' ;
KW_INCSYS   : 'isystem' ;
KW_INCLUDE  : 'include' ;
// A make variable, such as $(CC); one token.
KW_VAR      : '$(' .*? ')' ;

// Words and paths: my.c, /usr/bin/gcc, x86_64-linux-gnu, C:\include (with COLON BACKSLASH).
ID : ID_START ID_PART* ;

QUOTE      : '"' ;
NEWLINE    : '\n' | '\r' ;
WS         : ' ' | '\t' ;
// \# inside a macro value, as in -D"STR(s)=\#s"
HASH2      : '\\#' ;
// A backslash at the end of a line continues the command line.
LINE_BREAK : '\\' NEWLINE -> channel(HIDDEN) ;
BACKSLASH  : '\\' ;
// Up to and including the end of the line, as in kefax.
LINE_COMMENT : '#' ~[\r\n]* NEWLINE? -> channel(HIDDEN) ;
// Anything else is part of a path or a macro value.
ANY_OTHER : . ;

fragment ID_START : [A-Za-z_/.0-9] ;
fragment ID_PART  : ID_START | '\\' | '-' ;
