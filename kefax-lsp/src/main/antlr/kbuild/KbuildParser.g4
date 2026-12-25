// A Linux kernel Kbuild file (Makefile syntax), ported from kefax's Kbuild.xtext.
parser grammar KbuildParser;

options { tokenVocab = KbuildLexer; }

@header {
package at.jku.weiner.kefax.kbuild;
}

// One entry per line, so a broken line stays local. ifeq, ifndef and targets span lines.
file  : line (NEWLINE line)* EOF ;
line  : entry? ;
entry
    : conditional
    | ifndef
    | objects
    | configObjects
    | target
    | append
    | assignment
    | INCLUDE
    ;

// obj-y += foo.o and obj-m := bar.o
objects       : (OBJ_Y | OBJ_M) appendOp values ;
// obj-$(CONFIG_FOO) += foo.o
configObjects : OBJ variable appendOp values ;
// hostprogs-y += conmakehash, ccflags-$(CONFIG_X) := -DX
append        : SYMBOL variable? appendOp values (EQ values)? ;
// CFLAGS = -O2
assignment    : SYMBOL variable? EQ values ;
appendOp      : (PLUS | COLON) EQ ;

// foo.o: bar.c, with recipe lines that start with a tab
target : values COLON (SEMICOLON | values (NEWLINE INDENT values)*) ;

// ifeq ($(CONFIG_FOO),y) ... else ... endif, and ifneq
conditional
    : (IFEQ | IFNEQ) condition NEWLINE+ INDENT? body NEWLINE+
      (ELSE NEWLINE+ INDENT? (objects | configObjects) NEWLINE+)?
      ENDIF
    ;
condition : LPAREN (variable COMMA (Y | M) | shellCmd COMMA?) RPAREN ;
body      : objects | configObjects | shellCmd ;

// ifndef CONFIG_FOO ... endif
ifndef : IFNDEF SYMBOL NEWLINE+ INDENT? objects NEWLINE+ ENDIF ;

values : value+ ;
value
    : SYMBOL SLASH?
    | variable SLASH?
    | shellCmd
    | STRING
    | SHELL_CHAR
    ;

// $(CONFIG_FOO) or $X
variable : DOLLAR (SYMBOL | LPAREN SYMBOL RPAREN) ;
// $(addprefix $(obj)/,$(objs)) and include lines
shellCmd  : DOLLAR LPAREN SYMBOL shellPart+ RPAREN | INCLUDE ;
shellPart : variable | shellCmd | SYMBOL | SLASH | STRING | COMMA | SHELL_CHAR ;
