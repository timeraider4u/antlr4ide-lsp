grammar References;

channels { COMMENTS }

start : ex‸pression EOF ;
expression : term (PLUS te‸rm)* ;
‸term : ID | '(' expression ')' ;

PLUS : '+' ;
ID : [a-z]+ ;
WS : [ \t\r\n]+ -> channel(COMM‸ENTS) ;
STRING : '"' -> pushMode(INS‸IDE) ;

// expression in a comment is no reference‸
mode INSIDE;
END : '"' -> popMode ;
