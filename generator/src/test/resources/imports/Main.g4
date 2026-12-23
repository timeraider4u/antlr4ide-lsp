grammar Main;

import Shared;

prog : item* EOF ;
ID : [a-z]+ ;
WS : [ \t\r\n]+ -> skip ;
