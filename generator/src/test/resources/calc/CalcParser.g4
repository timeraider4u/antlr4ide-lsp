parser grammar CalcParser;

options { tokenVocab = CalcLexer; }

@header {
package com.example.calc;
}

sums : sum (SEMI sum)* ;
sum  : term (PLUS term)* ;
term : Identifier | IntLiteral ;
