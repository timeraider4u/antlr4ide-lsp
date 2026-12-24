// A kernel build .cmd file (the compiler command line of each object file), ported from
// kefax's CmdArgs.xtext.
parser grammar CmdArgsParser;

options { tokenVocab = CmdArgsLexer; }

@header {
package at.jku.weiner.kefax.cmdargs;
}

file    : (cmdLine (NEWLINE* cmdLine)*)? NEWLINE? EOF ;
cmdLine : assignment | target ;

// foo.o: $(deps) with the dependencies on this line or on indented lines
target : identifier COLON (fillUp argument)* WS* NEWLINE ;
fillUp : WS+ | WS* NEWLINE WS+ ;

// cmd_foo.o := gcc -Wall -DFOO -Iinclude -c -o foo.o foo.c
assignment : identifier WS+ COLON ASSIGN WS+ argument (WS+ argument)* WS? ;

argument
    : KW_DEFINE macro
    | KW_INCDIR pathCmd
    | MINUS KW_INCSYS WS+ pathCmd
    | MINUS KW_NOSTDINC
    | MINUS KW_INCLUDE WS+ pathCmd
    | KW_OUTPUT WS+ pathCmd
    | KW_LANG WS+ pathCmd
    | MINUS MINUS? option?
    | identifier
    ;

// -DFOO, -DFOO=1, -DMAX(a,b)=..., -D"FOO"
macro
    : simpleMacro
    | objectMacro
    | functionMacro
    | stringMacro
    ;
simpleMacro   : macroName ;
objectMacro   : macroName ASSIGN code ;
functionMacro : macroName LPAREN (macroName (COMMA macroName)*)? RPAREN ASSIGN code ;
stringMacro   : QUOTE macro QUOTE ;
macroName     : identifier | KW_NOSTDINC | KW_INCSYS | KW_INCLUDE | ANY_OTHER ;
code
    : ( identifier | LPAREN | RPAREN | KW_NOSTDINC | KW_INCSYS | KW_INCLUDE | ANY_OTHER | HASH2
      | COMMA
      )+
    ;

// A path, or a quoted path that may hold spaces
pathCmd    : pathPart+ | QUOTE (pathPart | WS)+ QUOTE ;
pathPart   : identifier | KW_NOSTDINC | KW_INCSYS | KW_INCLUDE | ANY_OTHER ;

// -Wall, -fno-common, -Wp,-MD,foo.d, -mcmodel=kernel
option            : optionPart+ (COMMA MINUS? optionPart+)* ;
optionPart        : identifier optionContinuation* ;
optionContinuation : KW_NOSTDINC | KW_INCSYS | KW_INCLUDE | ASSIGN | ANY_OTHER ;

identifier : ID (COLON BACKSLASH ID)* | KW_VAR ;
