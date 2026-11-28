package org.openfitnessframework.off.core;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonNumbers;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.json.internal.StrictJsonReader;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.Durations;
import org.openfitnessframework.off.core.value.Identifiers;
import org.openfitnessframework.off.core.value.Timestamps;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.TypedValues;
import org.openfitnessframework.off.core.value.Uris;
import org.openfitnessframework.off.core.value.ValueType;

class DeterminismTest {

  /** Runs every kind of check and collects all results (values, violations, messages). */
  private static List<Object> runAll() {
    List<Object> results = new ArrayList<>();
    for (String json :
        List.of(
            "{\"a\": [1, 2.50, -3e-2], \"b\": \"\u00e9\u0130\u0131\"}",
            "{\"a\": 1, \"a\": 2}",
            "[1, 2,]",
            "\"\\uD800\"",
            "[" + "[".repeat(64) + "]".repeat(64) + "]")) {
      results.add(OffJson.parse(json.getBytes(UTF_8)));
    }
    results.add(
        JsonNumbers.checkIntegerOnly(
            OffJson.parse("{\"x\": 1.0, \"y\": 9007199254740992}".getBytes(UTF_8)).value(), ""));
    results.add(Durations.parse(new JsonNumber("-1"), "/d"));
    results.add(Uris.checkHttps("HTTPS://I.example", "/u"));
    results.add(Identifiers.checkLocalId("\u0130d", "/id"));
    results.add(Identifiers.checkSpecVersion("0.3-DRAFT", "/v"));
    results.add(Timestamps.parse("2026-11-28T18:17:14Z", "/t"));
    results.add(Timestamps.parse("2026-11-28T18:17:14+01:00", "/t"));
    results.add(Timestamps.format(Timestamps.parse("0001-01-01T00:00:00Z", "").value()));
    TypedValue a = new TypedValue(ValueType.DECIMAL, "1.50", "urn:unit:a");
    TypedValue b = new TypedValue(ValueType.DECIMAL, "1.5", "urn:unit:b");
    results.add(TypedValues.compare(a, ComparisonOperator.LT, b));
    results.add(TypedValues.compare(a, ComparisonOperator.EQ, a));
    return results;
  }

  @Test
  @DisplayName("§4.1/§4.2 AC-35: results do not depend on the default locale or time zone")
  void localeAndTimeZone() {
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    try {
      Locale.setDefault(Locale.ROOT);
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      List<Object> reference = runAll();
      for (String tag : List.of("tr-TR", "de-DE", "ar-EG", "hi-IN", "th-TH-u-nu-thai", "ja-JP")) {
        for (String id : List.of("Pacific/Kiritimati", "America/St_Johns", "Asia/Kathmandu")) {
          Locale.setDefault(Locale.forLanguageTag(tag));
          TimeZone.setDefault(TimeZone.getTimeZone(id));
          assertThat(runAll()).as(tag + " " + id).isEqualTo(reference);
        }
      }
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }

  @Test
  @DisplayName("§4.1/§4.2 AC-36: no global mutable state; public value types are immutable")
  void noGlobalMutableState() {
    List<Class<?>> classes =
        List.of(
            Validation.class,
            Validation.Valid.class,
            Validation.Invalid.class,
            Violation.class,
            ViolationCode.class,
            SourcePosition.class,
            OffJson.class,
            JsonLimits.class,
            JsonObject.class,
            JsonArray.class,
            JsonString.class,
            JsonNumber.class,
            JsonBoolean.class,
            JsonNull.class,
            JsonPointer.class,
            JsonNumbers.class,
            StrictJsonReader.class,
            Uris.class,
            Identifiers.class,
            TypedValue.class,
            TypedValues.class,
            ValueType.class,
            ComparisonOperator.class,
            Timestamps.class,
            Durations.class);
    for (Class<?> type : classes) {
      for (Field field : type.getDeclaredFields()) {
        if (Modifier.isStatic(field.getModifiers())) {
          assertThat(Modifier.isFinal(field.getModifiers()))
              .as(type.getSimpleName() + "." + field.getName() + " is final")
              .isTrue();
        }
      }
      if (type.isRecord()) {
        for (Field field : type.getDeclaredFields()) {
          assertThat(Modifier.isFinal(field.getModifiers())).isTrue();
        }
      }
    }
  }
}
