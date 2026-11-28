package org.openfitnessframework.off.core.value;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonString;

class TimestampsTest {

  @ParameterizedTest(name = "§4.2 AC-32/AC-34: {0} is valid and round-trips")
  @ValueSource(
      strings = {
        "2026-11-28T18:17:14Z",
        "2028-02-29T00:00:00Z",
        "2000-02-29T12:00:00Z",
        "1970-01-01T00:00:00Z",
        "0001-01-01T00:00:00Z",
        "9999-12-31T23:59:59Z",
        "2026-04-30T23:59:59Z",
        "2026-12-31T00:00:00Z"
      })
  void valid(String text) {
    Instant instant = Timestamps.parse(text, "/t").value();
    assertThat(Timestamps.format(instant)).isEqualTo(text);
    assertThat(Timestamps.parse(new JsonString(text), "/t").value()).isEqualTo(instant);
  }

  @Test
  @DisplayName("§4.2 AC-32: parsed instants are UTC")
  void utc() {
    assertThat(Timestamps.parse("1970-01-01T00:00:01Z", "").value())
        .isEqualTo(Instant.ofEpochSecond(1));
    assertThat(Timestamps.parse("2026-11-28T18:17:14Z", "").value())
        .isEqualTo(Instant.parse("2026-11-28T18:17:14Z"));
  }

  @ParameterizedTest(name = "§4.2 AC-32/AC-33: \"{0}\" is rejected with INVALID_TIMESTAMP")
  @ValueSource(
      strings = {
        "2027-02-29T00:00:00Z",
        "1900-02-29T00:00:00Z",
        "2026-04-31T00:00:00Z",
        "2026-13-01T00:00:00Z",
        "2026-00-01T00:00:00Z",
        "2026-01-00T00:00:00Z",
        "2026-01-32T00:00:00Z",
        "2026-11-28t18:17:14Z",
        "2026-11-28T18:17:14z",
        "2026-11-28 18:17:14Z",
        "2026-11-28T18:17:14+00:00",
        "2026-11-28T18:17:14-00:00",
        "2026-11-28T18:17:14",
        "2026-11-28T18:17:14.000Z",
        "2026-11-28T18:17:14.5Z",
        "2026-12-31T23:59:60Z",
        "2026-11-28T24:00:00Z",
        "2026-11-28T18:60:00Z",
        "0000-01-01T00:00:00Z",
        "10000-01-01T00:00:00Z",
        "026-11-28T18:17:14Z",
        "+2026-11-28T18:17:14Z",
        "2026-1-28T18:17:14Z",
        "2026/11/28T18:17:14Z",
        "2026-11-28T18-17-14Z",
        "２026-11-28T18:17:14Z",
        "",
        "2026-11-28"
      })
  void invalid(String text) {
    Violation v = Timestamps.parse(text, "/t").violations().get(0);
    assertThat(v.code()).isEqualTo(ViolationCode.INVALID_TIMESTAMP);
    assertThat(v.pointer()).isEqualTo("/t");
  }

  @Test
  @DisplayName("§4.2 AC-33: a non-string timestamp is rejected")
  void nonString() {
    assertThat(Timestamps.parse(new JsonNumber("0"), "/t").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_TIMESTAMP);
  }

  @Test
  @DisplayName("§4.2 AC-34: ordering compares the instants")
  void ordering() {
    Instant a = Timestamps.parse("2026-11-28T18:17:14Z", "").value();
    Instant b = Timestamps.parse("2026-11-28T18:17:15Z", "").value();
    Instant c = Timestamps.parse("0999-01-01T00:00:00Z", "").value();
    assertThat(a).isBefore(b);
    assertThat(c).isBefore(a);
  }

  @Test
  @DisplayName("§4.2: formatting rejects fractional seconds and years outside 0001-9999")
  void formatRange() {
    assertThatThrownBy(() -> Timestamps.format(Instant.ofEpochSecond(0, 1)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Timestamps.format(Instant.parse("+10000-01-01T00:00:00Z")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Timestamps.format(Instant.parse("0000-12-31T23:59:59Z")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
