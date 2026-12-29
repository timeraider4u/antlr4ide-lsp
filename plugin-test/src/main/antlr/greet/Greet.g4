// Greetings: hello world!
grammar Greet;

@header {
package org.example.greet;
}

greeting
    : ('hello' NAME '!')* EOF
    ;

NAME
    : [a-z]+
    ;

WS
    : [ \t\r\n]+ -> skip
    ;
