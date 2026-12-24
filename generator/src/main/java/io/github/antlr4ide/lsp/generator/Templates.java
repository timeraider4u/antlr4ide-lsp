package io.github.antlr4ide.lsp.generator;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.RecordComponent;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import org.stringtemplate.v4.Interpreter;
import org.stringtemplate.v4.ModelAdaptor;
import org.stringtemplate.v4.ST;
import org.stringtemplate.v4.STGroupFile;
import org.stringtemplate.v4.misc.ErrorBuffer;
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
    var errors = new Errors();
    var group = new STGroupFile(resource(groupFile), StandardCharsets.UTF_8.name(), '%', '%');
    group.setListener(errors);
    group.registerModelAdaptor(Record.class, new RecordAdaptor());
    ST st = group.getInstanceOf(template);
    if (st == null) {
      throw failure(groupFile, "no template " + template, errors);
    }
    attributes.forEach(st::add);
    String text = st.render();
    if (!errors.errors.isEmpty()) {
      throw failure(groupFile, "template errors", errors);
    }
    // StringTemplate ends lines as the platform does; generated files are the same everywhere.
    return text.replace(System.lineSeparator(), "\n");
  }

  /** The generator's own version and the ANTLR version it was built with. */
  static Properties versions() {
    var properties = new Properties();
    try (InputStream in = resource("generator.properties").openStream()) {
      properties.load(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return properties;
  }

  private static URL resource(String name) {
    URL url = Templates.class.getResource(name);
    if (url == null) {
      throw new IllegalStateException("missing resource " + name);
    }
    return url;
  }

  private static IllegalStateException failure(String groupFile, String what, ErrorBuffer errors) {
    var text = new StringBuilder(groupFile).append(": ").append(what);
    errors.errors.forEach(message -> text.append("; ").append(message));
    return new IllegalStateException(text.toString());
  }

  /** All of StringTemplate's errors: its own {@link ErrorBuffer} drops unknown properties. */
  private static final class Errors extends ErrorBuffer {

    @Override
    public void runTimeError(STMessage msg) {
      errors.add(msg);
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
