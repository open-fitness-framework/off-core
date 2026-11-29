package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonNumber;

/** JCS and {@code --pretty} output (AC-6). */
class ResultsTest {

  private static String pretty(String jcs) {
    return new String(Results.pretty(jcs.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("AC-6: --pretty keeps strings, escapes and empty containers")
  void pretty() {
    assertThat(pretty("{\"a\":[],\"b\":{},\"c\":\"x,{[:\\\"]}\",\"d\":[1,true,null]}"))
        .isEqualTo(
            "{\n  \"a\": [],\n  \"b\": {},\n  \"c\": \"x,{[:\\\"]}\",\n  \"d\": [\n    1,\n"
                + "    true,\n    null\n  ]\n}");
  }

  @Test
  @DisplayName("AC-6: a tree that is not canonicalizable is an internal error")
  void notCanonicalizable() {
    assertThatThrownBy(() -> Results.json(new JsonNumber("0.5"), false))
        .isInstanceOf(IllegalStateException.class);
  }
}
