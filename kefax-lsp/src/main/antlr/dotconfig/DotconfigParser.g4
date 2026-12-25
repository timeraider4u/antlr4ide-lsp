// A Linux kernel .config file, ported from kefax's Dotconfig.xtext.
parser grammar DotconfigParser;

options { tokenVocab = DotconfigLexer; }

@header {
package at.jku.weiner.kefax.dotconfig;
}

// Every decision needs one token of lookahead, so a broken line stays local: the parser
// recovers inside it and goes on with the next line.
file       : line (NEWLINE line)* EOF ;
line       : entry? ;
entry      : assignment | notSet ;
assignment : NAME EQ value ;
notSet     : NOT_SET ;
value      : tristate | HEX | INT | STRING ;
tristate   : Y | N | M ;
