lexer grammar CalcLexer;

@header {
package com.example.calc;
}

PLUS       : '+' ;
SEMI       : ';' ;
Identifier : [a-z]+ ;
IntLiteral : [0-9]+ ;
BlockComment : '/*' .*? '*/' -> channel(HIDDEN) ;
WS         : [ \t\r\n]+ -> skip ;
