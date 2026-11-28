package org.openfitnessframework.off.core.value;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class ExactComparisonTest {

  @Test
  @DisplayName("§4.2 AC-27: exact comparison agrees with BigDecimal for all value pairs")
  void agreesWithBigDecimal() {
    List<String> values = new ArrayList<>(List.of("0", "0.0", "0.000", "1", "-1", "10", "9.99"));
    SplittableRandom random = new SplittableRandom(42);
    for (int i = 0; i < 300; i++) {
      StringBuilder sb = new StringBuilder();
      boolean negative = random.nextBoolean();
      String intPart =
          random.nextInt(4) == 0
              ? "0"
              : String.valueOf(1 + random.nextInt(random.nextInt(3) == 0 ? 9 : 1000));
      sb.append(intPart);
      if (random.nextBoolean()) {
        sb.append('.');
        int digits = 1 + random.nextInt(4);
        for (int d = 0; d < digits; d++) {
          sb.append((char) ('0' + random.nextInt(random.nextBoolean() ? 2 : 10)));
        }
      }
      String text = sb.toString();
      boolean zero = new BigDecimal(text).signum() == 0;
      values.add(negative && !zero ? "-" + text : text);
    }
    for (String a : values) {
      for (String b : values) {
        int expected = new BigDecimal(a).compareTo(new BigDecimal(b));
        assertThat(TypedValues.compareDecimalStrings(a, b)).as(a + " vs " + b).isEqualTo(expected);
      }
    }
  }

  @Test
  @Timeout(10)
  @DisplayName("§4.2 AC-25/AC-27: comparing 1 MiB values is fast (no quadratic conversion)")
  void longValues() {
    String nines = "9".repeat(1024 * 1024 - 10);
    String unit = "urn:unit:x";
    TypedValue a = new TypedValue(ValueType.INTEGER, nines, unit);
    TypedValue b = new TypedValue(ValueType.INTEGER, nines.substring(1) + "8", unit);
    long start = System.nanoTime();
    assertThat(TypedValues.compare(a, ComparisonOperator.GT, b).value()).isTrue();
    TypedValue c = new TypedValue(ValueType.DECIMAL, "0." + nines, unit);
    TypedValue d = new TypedValue(ValueType.DECIMAL, "0." + nines + "1", unit);
    assertThat(TypedValues.compare(c, ComparisonOperator.LT, d).value()).isTrue();
    assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
  }
}
