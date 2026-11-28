package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonValue;

class ModelConstraintsTest {

  private static final List<Class<?>> TYPES =
      List.of(
          Digest.class,
          ArtifactRef.class,
          AssetBinding.class,
          Scope.class,
          Coverage.class,
          Tool.class,
          Assessment.class,
          TestResult.class,
          AssertionRecord.class,
          EvidenceItem.class,
          FitnessReport.class,
          FitnessReportCredential.class);

  /** A credential with several violations, for determinism checks. */
  private static JsonValue broken() {
    JsonValue c = Fixtures.with(Fixtures.a2(), "/issuer", "\"http://x.example\"");
    c = Fixtures.with(c, Fixtures.BODY + "/assertions/1/value/value", "\"1e3\"");
    c = Fixtures.with(c, Fixtures.BODY + "/evidence/0/mediaType", "\"json\"");
    return Fixtures.with(c, "/name", "\"n\"");
  }

  @Test
  @DisplayName("§6 AC-39: model types are records with final fields; no static mutable state")
  void immutableTypes() throws ClassNotFoundException {
    List<Class<?>> all = new ArrayList<>(TYPES);
    all.add(Extensions.class);
    all.add(Class.forName("org.openfitnessframework.off.core.model.internal.ReportReader"));
    all.add(Class.forName("org.openfitnessframework.off.core.model.internal.ReportWriter"));
    all.add(Class.forName("org.openfitnessframework.off.core.model.internal.MediaTypes"));
    for (Class<?> type : all) {
      for (Field field : type.getDeclaredFields()) {
        if (Modifier.isStatic(field.getModifiers())) {
          assertThat(Modifier.isFinal(field.getModifiers()))
              .as(type.getSimpleName() + "." + field.getName())
              .isTrue();
        }
      }
    }
    for (Class<?> type : TYPES) {
      assertThat(type.isRecord()).as(type.getSimpleName()).isTrue();
    }
  }

  @Test
  @DisplayName("§6 AC-39: the model sources use no network, files, clock or reflection")
  void noForbiddenApis() throws IOException {
    Path dir = Path.of("src/main/java/org/openfitnessframework/off/core/model");
    List<String> forbidden =
        List.of(
            "java.net",
            "java.io.File",
            "java.nio.file",
            "Instant.now",
            "Clock",
            "System.currentTimeMillis",
            "LocalDateTime.now",
            "java.lang.reflect",
            "ThreadLocal");
    try (Stream<Path> files = Files.walk(dir)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
        String source = Files.readString(file, StandardCharsets.UTF_8);
        for (String api : forbidden) {
          assertThat(source).as(file + " uses " + api).doesNotContain(api);
        }
      }
    }
  }

  @Test
  @DisplayName("§6 AC-5 AC-39: concurrent reads give identical results")
  void threadSafe() throws Exception {
    JsonValue broken = broken();
    Validation<FitnessReportCredential> reference = FitnessReportCredential.read(broken);
    assertThat(reference.violations()).hasSize(4);
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Validation<FitnessReportCredential>>> futures = new ArrayList<>();
      for (int i = 0; i < 64; i++) {
        futures.add(pool.submit(() -> FitnessReportCredential.read(broken)));
      }
      for (Future<Validation<FitnessReportCredential>> f : futures) {
        assertThat(f.get().violations()).isEqualTo(reference.violations());
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  @DisplayName("§6 AC-5: results do not depend on the default locale or time zone")
  void localeAndTimeZone() {
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    try {
      Locale.setDefault(Locale.ROOT);
      TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
      Validation<FitnessReportCredential> reference = FitnessReportCredential.read(broken());
      Locale.setDefault(Locale.forLanguageTag("tr-TR"));
      TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kathmandu"));
      assertThat(FitnessReportCredential.read(broken())).isEqualTo(reference);
      assertThat(FitnessReportCredential.read(Fixtures.a2()).value().toJson())
          .isEqualTo(Fixtures.a2());
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }
}
