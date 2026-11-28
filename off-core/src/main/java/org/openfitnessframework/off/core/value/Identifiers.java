package org.openfitnessframework.off.core.value;

import org.openfitnessframework.off.core.OffCore;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Checks for local identifiers and {@code specVersion} (OFF 0.3 §4.1).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public final class Identifiers {

  private Identifiers() {}

  /**
   * Checks that a value is a local identifier: {@code [A-Za-z][A-Za-z0-9_-]*} exactly (ASCII).
   *
   * <p>Violation code: {@code INVALID_LOCAL_ID}.
   *
   * @param value the value
   * @param pointer JSON Pointer of the value
   * @return the unchanged value, or the violation
   */
  public static Validation<String> checkLocalId(String value, String pointer) {
    if (!isLocalId(value)) {
      return Validation.invalid(
          new Violation(
              ViolationCode.INVALID_LOCAL_ID,
              pointer,
              "\"" + value + "\" is not a local identifier ([A-Za-z][A-Za-z0-9_-]*)"));
    }
    return Validation.valid(value);
  }

  /**
   * Checks that a JSON value is a string holding a local identifier.
   *
   * <p>Violation code: {@code INVALID_LOCAL_ID} (also for a non-string).
   *
   * @param value the JSON value
   * @param pointer JSON Pointer of the value
   * @return the string, or the violation
   */
  public static Validation<String> checkLocalId(JsonValue value, String pointer) {
    if (value instanceof JsonString s) {
      return checkLocalId(s.value(), pointer);
    }
    return Validation.invalid(
        new Violation(
            ViolationCode.INVALID_LOCAL_ID,
            pointer,
            "expected a local identifier string, found " + value.jsonType()));
  }

  /**
   * Checks that a value is exactly the supported specification version {@value
   * OffCore#SPEC_VERSION}.
   *
   * <p>Violation code: {@code SPEC_VERSION_MISMATCH}.
   *
   * @param value the value
   * @param pointer JSON Pointer of the value
   * @return the unchanged value, or the violation
   */
  public static Validation<String> checkSpecVersion(String value, String pointer) {
    if (!OffCore.SPEC_VERSION.equals(value)) {
      return Validation.invalid(
          new Violation(
              ViolationCode.SPEC_VERSION_MISMATCH,
              pointer,
              "specVersion \"" + value + "\" is not \"" + OffCore.SPEC_VERSION + "\""));
    }
    return Validation.valid(value);
  }

  /**
   * Checks that a JSON value is the string {@value OffCore#SPEC_VERSION}.
   *
   * <p>Violation code: {@code SPEC_VERSION_MISMATCH} (also for a non-string).
   *
   * @param value the JSON value
   * @param pointer JSON Pointer of the value
   * @return the string, or the violation
   */
  public static Validation<String> checkSpecVersion(JsonValue value, String pointer) {
    if (value instanceof JsonString s) {
      return checkSpecVersion(s.value(), pointer);
    }
    return Validation.invalid(
        new Violation(
            ViolationCode.SPEC_VERSION_MISMATCH,
            pointer,
            "expected specVersion string \""
                + OffCore.SPEC_VERSION
                + "\", found "
                + value.jsonType()));
  }

  private static boolean isLocalId(String value) {
    if (value.isEmpty() || !isAlpha(value.charAt(0))) {
      return false;
    }
    for (int i = 1; i < value.length(); i++) {
      char c = value.charAt(i);
      if (!isAlpha(c) && !(c >= '0' && c <= '9') && c != '_' && c != '-') {
        return false;
      }
    }
    return true;
  }

  private static boolean isAlpha(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
  }
}
