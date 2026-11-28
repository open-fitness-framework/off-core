package org.openfitnessframework.off.core.value;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonString;

class DurationsTest {

  @Test
  @DisplayName("§4.2 AC-16: plain integers from 0 to 9007199254740991 are durations")
  void valid() {
    assertThat(Durations.parse(new JsonNumber("0"), "/d").value()).isZero();
    assertThat(Durations.parse(new JsonNumber("3600"), "/d").value()).isEqualTo(3600L);
    assertThat(Durations.parse(new JsonNumber("9007199254740991"), "/d").value())
        .isEqualTo(9_007_199_254_740_991L);
  }

  @ParameterizedTest(name = "§4.2 AC-16: duration {0} is rejected with INVALID_DURATION")
  @ValueSource(strings = {"-1", "-0", "1.5", "60.0", "6e1", "9007199254740992"})
  void invalidNumbers(String text) {
    Violation v = Durations.parse(new JsonNumber(text), "/d").violations().get(0);
    assertThat(v.code()).isEqualTo(ViolationCode.INVALID_DURATION);
    assertThat(v.pointer()).isEqualTo("/d");
  }

  @Test
  @DisplayName("§4.2 AC-16: strings and other JSON types are not durations")
  void invalidTypes() {
    assertThat(Durations.parse(new JsonString("60"), "/d").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_DURATION);
    assertThat(Durations.parse(JsonBoolean.TRUE, "/d").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_DURATION);
  }
}
