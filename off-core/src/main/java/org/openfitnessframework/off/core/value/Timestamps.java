package org.openfitnessframework.off.core.value;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Parses and formats OFF timestamps {@code YYYY-MM-DDTHH:MM:SSZ} (OFF 0.3 §4.2).
 *
 * <p>Only UTC with uppercase {@code T} and {@code Z}, years 0001–9999, real calendar dates
 * (Gregorian leap years), hours 00–23, minutes and seconds 00–59 (no leap seconds), no fractional
 * seconds and no offsets. Parsing and formatting do not depend on the JVM's locale or time zone and
 * never read the clock. Formatting a parsed timestamp gives the identical string; ordering compares
 * the {@link Instant}s.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.2</a>
 */
public final class Timestamps {

  private static final int LENGTH = "YYYY-MM-DDTHH:MM:SSZ".length();

  private Timestamps() {}

  /**
   * Parses a timestamp.
   *
   * <p>Violation code: {@code INVALID_TIMESTAMP}.
   *
   * @param text the timestamp text
   * @param pointer JSON Pointer of the value
   * @return the instant, or the violation
   */
  public static Validation<Instant> parse(String text, String pointer) {
    String problem = problem(text);
    if (problem != null) {
      return Validation.invalid(
          new Violation(
              ViolationCode.INVALID_TIMESTAMP,
              pointer,
              "\"" + text + "\" is not a timestamp YYYY-MM-DDTHH:MM:SSZ: " + problem));
    }
    LocalDate date = LocalDate.of(number(text, 0, 4), number(text, 5, 2), number(text, 8, 2));
    long seconds =
        date.toEpochDay() * 86_400L
            + number(text, 11, 2) * 3_600L
            + number(text, 14, 2) * 60L
            + number(text, 17, 2);
    return Validation.valid(Instant.ofEpochSecond(seconds));
  }

  /**
   * Parses a JSON value as timestamp.
   *
   * <p>Violation code: {@code INVALID_TIMESTAMP} (also for a non-string).
   *
   * @param value the JSON value
   * @param pointer JSON Pointer of the value
   * @return the instant, or the violation
   */
  public static Validation<Instant> parse(JsonValue value, String pointer) {
    if (value instanceof JsonString s) {
      return parse(s.value(), pointer);
    }
    return Validation.invalid(
        new Violation(
            ViolationCode.INVALID_TIMESTAMP,
            pointer,
            "expected a timestamp string, found " + value.jsonType()));
  }

  /**
   * Formats an instant as {@code YYYY-MM-DDTHH:MM:SSZ}.
   *
   * @param instant the instant, at a whole second between 0001-01-01T00:00:00Z and
   *     9999-12-31T23:59:59Z
   * @return the timestamp text
   * @throws IllegalArgumentException if the instant has fractional seconds or is out of range
   */
  public static String format(Instant instant) {
    if (instant.getNano() != 0) {
      throw new IllegalArgumentException("timestamp has fractional seconds: " + instant);
    }
    LocalDateTime t = LocalDateTime.ofEpochSecond(instant.getEpochSecond(), 0, ZoneOffset.UTC);
    if (t.getYear() < 1 || t.getYear() > 9999) {
      throw new IllegalArgumentException("timestamp outside the years 0001-9999: " + instant);
    }
    return pad(t.getYear(), 4)
        + "-"
        + pad(t.getMonthValue(), 2)
        + "-"
        + pad(t.getDayOfMonth(), 2)
        + "T"
        + pad(t.getHour(), 2)
        + ":"
        + pad(t.getMinute(), 2)
        + ":"
        + pad(t.getSecond(), 2)
        + "Z";
  }

  private static @Nullable String problem(String text) {
    if (text.length() != LENGTH) {
      return "wrong length";
    }
    for (int i = 0; i < LENGTH; i++) {
      char expected = "dddd-dd-ddTdd:dd:ddZ".charAt(i);
      char c = text.charAt(i);
      if (expected == 'd' ? c < '0' || c > '9' : c != expected) {
        return "unexpected character at position " + (i + 1);
      }
    }
    int year = number(text, 0, 4);
    int month = number(text, 5, 2);
    int day = number(text, 8, 2);
    if (year < 1) {
      return "year 0000";
    }
    if (month < 1 || month > 12) {
      return "month out of range";
    }
    if (day < 1 || day > daysInMonth(year, month)) {
      return "day does not exist";
    }
    if (number(text, 11, 2) > 23) {
      return "hour out of range";
    }
    if (number(text, 14, 2) > 59) {
      return "minute out of range";
    }
    if (number(text, 17, 2) > 59) {
      return "second out of range";
    }
    return null;
  }

  private static int daysInMonth(int year, int month) {
    return switch (month) {
      case 2 -> (year % 4 == 0 && year % 100 != 0) || year % 400 == 0 ? 29 : 28;
      case 4, 6, 9, 11 -> 30;
      default -> 31;
    };
  }

  private static int number(String text, int start, int length) {
    int value = 0;
    for (int i = start; i < start + length; i++) {
      value = value * 10 + (text.charAt(i) - '0');
    }
    return value;
  }

  private static String pad(int value, int width) {
    String digits = Integer.toString(value);
    return "0".repeat(width - digits.length()) + digits;
  }
}
