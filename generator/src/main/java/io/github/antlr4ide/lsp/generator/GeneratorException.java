package io.github.antlr4ide.lsp.generator;

import java.util.List;

/** The generator cannot go on: the grammar, an entry, a settings file or the options are wrong. */
public final class GeneratorException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Every problem found, one line each, so that one run reports all of them. */
  @SuppressWarnings("serial") // List.copyOf returns a serializable list
  private final List<String> problems;

  public GeneratorException(List<String> problems) {
    super(String.join(System.lineSeparator(), problems));
    this.problems = List.copyOf(problems);
  }

  public GeneratorException(String problem) {
    this(List.of(problem));
  }

  public List<String> problems() {
    return problems;
  }
}
