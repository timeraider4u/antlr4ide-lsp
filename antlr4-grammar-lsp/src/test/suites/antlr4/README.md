# Test suites for the .g4 pack

`grammars-v4/` comes from [grammars-v4](https://github.com/antlr/grammars-v4) (MIT): the
examples of the ANTLR 4 grammar (`antlr/antlr4/examples`), the C grammar (`c/`, BSD) and the
ANTLR 4 grammar itself (BSD). Files with their own licence header keep it. The expected errors
of `three.g4` and `LexerElementLabel.g4` are upstream's `.errors` files, with columns counted
from 1.

`antlr4ide/` holds grammars of this repository and examples written for these tests.
