// "a : b c ;" defines a, "@a" uses it. nameDef is named like a definition but is only a name.
grammar Mini;

prog    : (ruleDef | use)* EOF ;
ruleDef : NAME ':' NAME* ';' ;
use     : '@' nameDef ;
nameDef : NAME options_? | STRING options_? ;
options_ : '<' NAME '>' ;

NAME   : [a-z]+ ;
STRING : '\'' ~'\''* '\'' ;
WS     : [ \t\r\n]+ -> skip ;
