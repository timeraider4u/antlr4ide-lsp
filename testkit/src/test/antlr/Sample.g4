// A tiny language for testing the testkit: lines of name = number;
grammar Sample;

@header {
package io.github.antlr4ide.lsp.testkit.sample;
}

file       : assignment* EOF ;
assignment : NAME '=' NUMBER ';' ;

NAME    : [a-z_]+ ;
NUMBER  : [0-9]+ ;
COMMENT : '#' ~[\r\n]* -> channel(HIDDEN) ;
WS      : [ \t\r\n]+ -> skip ;
