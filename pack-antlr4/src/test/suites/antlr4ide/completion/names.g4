‸grammar Names;

start : ‸ ;
expression : e‸ ;
term : ID | '(' expression ')' ;

ID : [a-z]+ ;
WS : [ \t\r\n]+ -> channel(‸) ;
STRING : '"' -> pushMode(‸) ;

mode INSIDE;
END : '"' -> popMode ;
