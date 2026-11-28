package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * A scope object (OFF 0.3 §4.5). In the core it is always {@code {"kind": "whole"}}.
 *
 * <p>Read on its own, kind {@code selection} (extension E1) counts as undeclared. Violation codes
 * of {@link #read}: {@code WRONG_JSON_TYPE}, {@code MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code
 * INVALID_ENUM_VALUE}, {@code UNDECLARED_EXTENSION}.
 *
 * @param kind the kind
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.5</a>
 */
public record Scope(ScopeKind kind) implements JsonConvertible {

  /** The core scope {@code {"kind": "whole"}}. */
  public static final Scope WHOLE = new Scope(ScopeKind.WHOLE);

  /** Creates a scope. */
  public Scope {
    Objects.requireNonNull(kind, "kind");
  }

  /**
   * Reads a scope object; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the scope or all violations
   */
  public static Validation<Scope> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readScope);
  }

  /**
   * Converts this scope to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.scope(kind);
  }
}
