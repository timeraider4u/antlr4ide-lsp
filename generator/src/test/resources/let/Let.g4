// A tiny combined grammar: one definition (letDecl), uses in varRef and expr.
grammar Let;

prog       : stmt* EOF ;
stmt       : letDecl | deleteStmt | printStmt ;
letDecl    : 'let' ID '=' expr ';' ;
deleteStmt : 'delete' varRef ';' ;
printStmt  : 'print' expr ';' ;
varRef     : ID ;
expr       : ID | NUMBER | STRING | '(' expr ')' ;

ID           : [a-z]+ ;
NUMBER       : [0-9]+ ;
STRING       : '"' ~'"'* '"' ;
LINE_COMMENT : '//' ~[\n]* -> channel(HIDDEN) ;
WS           : [ \t\r\n]+ -> skip ;
