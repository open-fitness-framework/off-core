package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.ViolationCode;

class ViolationCodeMappingTest {

  @ParameterizedTest(
      name = "§4.3–§6.4 / §6.3 AC-6: {0} maps to INVALID_VALUE (decided in off-specification#11)")
  @ValueSource(
      strings = {
        "MISSING_MEMBER",
        "UNKNOWN_MEMBER",
        "WRONG_JSON_TYPE",
        "INVALID_ENUM_VALUE",
        "EMPTY_ARRAY",
        "DUPLICATE_LOCAL_ID",
        "UNRESOLVED_EVIDENCE_REF",
        "RECORD_FORM_MISMATCH",
        "TOOL_REQUIRED",
        "INVALID_CONTEXT",
        "INVALID_CREDENTIAL_TYPE",
        "SUBJECT_ID_MISMATCH",
        "INVALID_DIGEST",
        "FRAGMENT_NOT_ALLOWED",
        "INVALID_MEDIA_TYPE",
        "INVALID_VALUE",
        "DUPLICATE_EXTENSION",
        "UNDECLARED_EXTENSION"
      })
  void invalidValue(String code) {
    assertThat(ViolationCode.valueOf(code).specReasonCode()).contains("INVALID_VALUE");
  }

  @Test
  @DisplayName("§6.1 / §6.3 / §2.2 AC-6: VALIDITY_ORDER and UNSUPPORTED_EXTENSION mappings")
  void others() {
    assertThat(ViolationCode.VALIDITY_ORDER.specReasonCode()).contains("INVALID_TIME");
    assertThat(ViolationCode.UNSUPPORTED_EXTENSION.specReasonCode())
        .contains("UNSUPPORTED_EXTENSION");
  }

  @ParameterizedTest(
      name =
          "§5–§11 / §6.3 PROJ-15 AC-7: {0} maps to INVALID_VALUE (decided in off-specification#11)")
  @ValueSource(
      strings = {
        "DUPLICATE_ENTRY",
        "OPERATOR_NOT_ALLOWED",
        "INVALID_RANGE",
        "DEFINITION_FORM_MISMATCH",
        "INVALID_SCHEMA",
        "INVALID_KEY",
        "DECISION_FORM_MISMATCH",
        "INVALID_REASON_CODE"
      })
  void proj15Codes(String code) {
    assertThat(ViolationCode.valueOf(code).specReasonCode()).contains("INVALID_VALUE");
  }

  @Test
  @DisplayName(
      "§4.1–§11 AC-6 / PROJ-15 AC-7 / PROJ-5 AC-11 / PROJ-6 AC-22 / PROJ-7 AC-29: PROJ-3, -4, -15, -5, -6 and -7 codes are all codes")
  void allCodes() {
    assertThat(ViolationCode.values()).hasSize(18 + 20 + 7 + 3 + 5 + 11);
  }
}
