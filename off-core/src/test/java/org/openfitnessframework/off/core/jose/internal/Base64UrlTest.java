package org.openfitnessframework.off.core.jose.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Random;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class Base64UrlTest {

  @Test
  @DisplayName("§8.1 AC-13: round trip with the JDK encoder for all lengths 0 … 99")
  void roundTrip() {
    Random random = new Random(7);
    for (int n = 0; n < 100; n++) {
      byte[] bytes = new byte[n];
      random.nextBytes(bytes);
      String text = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
      assertThat(Base64Url.encode(bytes)).isEqualTo(text);
      assertThat(Base64Url.decode(text)).isEqualTo(bytes);
      assertThat(Base64Url.encodeToAscii(bytes))
          .isEqualTo(text.getBytes(StandardCharsets.US_ASCII));
    }
  }

  @ParameterizedTest(name = "§8.1 AC-13: \"{0}\" is not canonical base64url")
  @ValueSource(strings = {"A", "AB", "ABC", "AAB", "QQ==", "QQ=", "Q Q", "Q+", "Q/", "Qé", "AAAAA"})
  void rejected(String text) {
    assertThat(Base64Url.decode(text)).isNull();
  }

  @Test
  @DisplayName("§8.1 AC-13: canonical forms are accepted")
  void accepted() {
    assertThat(Base64Url.decode("")).isEmpty();
    assertThat(Base64Url.decode("QQ")).containsExactly('A');
    assertThat(Base64Url.decode("QUE")).containsExactly('A', 'A');
    assertThat(Base64Url.decode("-_8")).containsExactly(0xfb, 0xff);
  }
}
