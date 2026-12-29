// Assignments of sums: x = 1 + y;
grammar Calc;

file
    : assignment* EOF
    ;

assignment
    : ID '=' expr ';'
    ;

expr
    : expr ('+' | '-') expr
    | '(' expr ')'
    | INT
    | ID
    ;

ID
    : [a-z]+
    ;

INT
    : [0-9]+
    ;

WS
    : [ \t\r\n]+ -> skip
    ;
