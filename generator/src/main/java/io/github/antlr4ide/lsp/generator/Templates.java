package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.stringtemplate.v4.AutoIndentWriter;
import org.stringtemplate.v4.Interpreter;
import org.stringtemplate.v4.ModelAdaptor;
import org.stringtemplate.v4.ST;
import org.stringtemplate.v4.STErrorListener;
import org.stringtemplate.v4.STGroupFile;
import org.stringtemplate.v4.misc.STMessage;
import org.stringtemplate.v4.misc.STNoSuchPropertyException;

/**
 * The generator's StringTemplate groups ({@code .stg} files, with {@code %name%} placeholders, as
 * {@code <} clashes with Java generics and {@code $} with Kotlin strings) and the build's versions.
 * A template error fails the run instead of leaving a gap in the written file.
 */
final class Templates {

  private Templates() {}

  /**
   * Renders one template of a group with the given attributes. Records are read by their
   * components, so a template says {@code %d.rule%} for a record {@code d}.
   *
   * @throws IllegalStateException if the group or the template has an error
   */
  static String render(String groupFile, String template, Map<String, ?> attributes) {
    URL url = Templates.class.getResource(groupFile);
    if (url == null) {
      throw new IllegalStateException("missing template group " + groupFile);
    }
    var errors = new Errors();
    var group = new STGroupFile(url, StandardCharsets.UTF_8.name(), '%', '%');
    group.setListener(errors);
    group.registerModelAdaptor(Record.class, new RecordAdaptor());
    ST st = group.getInstanceOf(template);
    if (st == null) {
      errors.messages.add("no template " + template);
      throw errors.failure(groupFile);
    }
    attributes.forEach(st::add);
    var text = new StringWriter();
    // The same line ends on every platform, so that generated files do not differ.
    try {
      st.write(new AutoIndentWriter(text, "\n"));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    if (!errors.messages.isEmpty()) {
      throw errors.failure(groupFile);
    }
    return text.toString();
  }

  /** The generator's own version and the ANTLR version it was built with. */
  static Properties versions() {
    var properties = new Properties();
    try (InputStream in = Templates.class.getResourceAsStream("generator.properties")) {
      if (in == null) {
        throw new IOException("missing resource generator.properties");
      }
      properties.load(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return properties;
  }

  private static final class Errors implements STErrorListener {

    private final List<String> messages = new ArrayList<>();

    @Override
    public void compileTimeError(STMessage msg) {
      messages.add(msg.toString());
    }

    @Override
    public void runTimeError(STMessage msg) {
      messages.add(msg.toString());
    }

    @Override
    public void IOError(STMessage msg) {
      messages.add(msg.toString());
    }

    @Override
    public void internalError(STMessage msg) {
      messages.add(msg.toString());
    }

    IllegalStateException failure(String groupFile) {
      return new IllegalStateException(groupFile + ": " + String.join("; ", messages));
    }
  }

  /** StringTemplate reads getters and public fields only; records have neither. */
  private static final class RecordAdaptor implements ModelAdaptor<Record> {

    @Override
    public Object getProperty(
        Interpreter interp, ST self, Record model, Object property, String propertyName)
        throws STNoSuchPropertyException {
      for (RecordComponent component : model.getClass().getRecordComponents()) {
        if (component.getName().equals(propertyName)) {
          try {
            return component.getAccessor().invoke(model);
          } catch (ReflectiveOperationException e) {
            throw new STNoSuchPropertyException(e, model, propertyName);
          }
        }
      }
      throw new STNoSuchPropertyException(null, model, propertyName);
    }
  }
}
