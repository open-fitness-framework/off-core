package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonValue;

class LargeReportTest {

  @Test
  @DisplayName("§6.2 AC-1 AC-5: 20,000 records are read and every problem is reported once")
  void manyRecords() {
    JsonValue record = Fixtures.get(Fixtures.a2Body(), "/assertions/0");
    List<JsonValue> records = new ArrayList<>();
    for (int i = 0; i < 20_000; i++) {
      records.add(Fixtures.with(record, "/id", "\"r" + i + "\""));
    }
    JsonValue body = Fixtures.with(Fixtures.a2Body(), "/assertions", new JsonArray(records));
    long start = System.nanoTime();
    Validation<FitnessReport> valid = FitnessReport.read(body);
    assertThat(valid.isValid()).isTrue();
    assertThat(valid.value().toJson()).isEqualTo(body);

    List<JsonValue> broken = new ArrayList<>(records);
    for (int i = 0; i < broken.size(); i++) {
      broken.set(i, Fixtures.with(broken.get(i), "/extra", "1"));
    }
    Validation<FitnessReport> invalid =
        FitnessReport.read(Fixtures.with(body, "/assertions", new JsonArray(broken)));
    assertThat(invalid.violations()).hasSize(20_000);
    assertThat(invalid.violations().get(19_999).pointer()).isEqualTo("/assertions/19999/extra");
    assertThat(invalid.violations()).allMatch(v -> v.code() == ViolationCode.UNKNOWN_MEMBER);
    // generous bound: catches quadratic behaviour, not machine speed
    assertThat((System.nanoTime() - start) / 1_000_000_000L).isLessThan(30);
  }
}
