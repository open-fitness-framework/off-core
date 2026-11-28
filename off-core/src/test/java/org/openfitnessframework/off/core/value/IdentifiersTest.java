package org.openfitnessframework.off.core.value;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonString;

class IdentifiersTest {

  @ParameterizedTest(name = "§4.1 AC-20: local identifier {0} is accepted")
  @ValueSource(strings = {"a", "Z", "req-1", "a_b", "A1-_z9"})
  void validLocalIds(String id) {
    assertThat(Identifiers.checkLocalId(id, "/id").value()).isEqualTo(id);
    assertThat(Identifiers.checkLocalId(new JsonString(id), "/id").value()).isEqualTo(id);
  }

  @ParameterizedTest(name = "§4.1 AC-20: local identifier \"{0}\" is rejected")
  @ValueSource(strings = {"", "1a", "_a", "-a", "a b", "a.b", "é", "a:b", " a", "a\n"})
  void invalidLocalIds(String id) {
    Violation v = Identifiers.checkLocalId(id, "/id").violations().get(0);
    assertThat(v.code()).isEqualTo(ViolationCode.INVALID_LOCAL_ID);
    assertThat(v.pointer()).isEqualTo("/id");
  }

  @Test
  @DisplayName("§4.1 AC-20: a non-string is not a local identifier")
  void nonStringLocalId() {
    assertThat(Identifiers.checkLocalId(new JsonNumber("1"), "/id").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_LOCAL_ID);
  }

  @Test
  @DisplayName("§4.1 AC-21: specVersion 0.3-draft is accepted")
  void specVersion() {
    assertThat(Identifiers.checkSpecVersion("0.3-draft", "/specVersion").value())
        .isEqualTo("0.3-draft");
    assertThat(Identifiers.checkSpecVersion(new JsonString("0.3-draft"), "").isValid()).isTrue();
  }

  @ParameterizedTest(name = "§4.1 AC-21: specVersion \"{0}\" is rejected")
  @ValueSource(strings = {"0.3", "0.3-DRAFT", " 0.3-draft", "0.3-draft ", "", "0.4-draft"})
  void wrongSpecVersion(String version) {
    Violation v = Identifiers.checkSpecVersion(version, "/specVersion").violations().get(0);
    assertThat(v.code()).isEqualTo(ViolationCode.SPEC_VERSION_MISMATCH);
    assertThat(v.pointer()).isEqualTo("/specVersion");
  }

  @Test
  @DisplayName("§4.1 AC-21: a non-string specVersion is rejected")
  void nonStringSpecVersion() {
    assertThat(Identifiers.checkSpecVersion(new JsonNumber("0.3"), "/v").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.SPEC_VERSION_MISMATCH);
  }
}
