package io.github.antlr4ide.lsp.generator;

import java.util.ArrayList;
import java.util.List;
import org.antlr.v4.Tool;
import org.antlr.v4.tool.ANTLRMessage;
import org.antlr.v4.tool.ANTLRToolListener;

/** Collects what the ANTLR tool reports, instead of letting it print to the console. */
final class ToolMessages implements ANTLRToolListener {

  private final Tool tool;
  private final List<String> errors = new ArrayList<>();
  private final List<String> warnings = new ArrayList<>();

  ToolMessages(Tool tool) {
    this.tool = tool;
  }

  @Override
  public void info(String msg) {
    // Version and progress lines: not needed.
  }

  @Override
  public void error(ANTLRMessage msg) {
    errors.add(render(msg));
  }

  @Override
  public void warning(ANTLRMessage msg) {
    warnings.add(render(msg));
  }

  private String render(ANTLRMessage msg) {
    return tool.errMgr.getMessageTemplate(msg).render();
  }

  void failOnErrors() {
    if (!errors.isEmpty()) {
      throw new GeneratorException(errors);
    }
  }

  List<String> warnings() {
    return List.copyOf(warnings);
  }
}
