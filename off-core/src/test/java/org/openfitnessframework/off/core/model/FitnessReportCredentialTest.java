package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.BODY;
import static org.openfitnessframework.off.core.model.Fixtures.a2;
import static org.openfitnessframework.off.core.model.Fixtures.assertCredential;
import static org.openfitnessframework.off.core.model.Fixtures.codes;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonValue;

class FitnessReportCredentialTest {

  @Test
  @DisplayName("Appendix A.2 / §6.1 AC-38: the worked example is valid and round-trips identically")
  void appendixA2() {
    Validation<FitnessReportCredential> result = FitnessReportCredential.read(a2());
    assertThat(result.violations()).isEmpty();
    FitnessReportCredential c = result.value();
    assertThat(c.id()).isEqualTo("https://validator.example/reports/2026-0042");
    assertThat(c.issuer()).isEqualTo("https://validator.example/issuer");
    assertThat(c.validFrom()).isEqualTo(Instant.parse("2026-11-02T10:00:00Z"));
    assertThat(c.validUntil()).isEqualTo(Instant.parse("2027-11-02T10:00:00Z"));
    assertThat(c.credentialSubjectId())
        .isEqualTo("https://data.city.example/buildings/snapshots/2026-11-01");
    assertThat(c.offReport().assertions()).hasSize(2);
    assertThat(java.util.Objects.requireNonNull(c.offReport().assertions().get(1).value()).value())
        .isEqualTo("0.987");
    assertThat(c.toJson()).isEqualTo(a2());
  }

  @Test
  @DisplayName("§6.1 AC-1: bytes are read with the strict reader")
  void bytes() {
    assertThat(FitnessReportCredential.read(Fixtures.a2Bytes()).isValid()).isTrue();
    assertThat(codes(FitnessReportCredential.read("{\"a\":1,}".getBytes(StandardCharsets.UTF_8))))
        .containsExactly(v(JSON_SYNTAX, ""));
    assertThat(
            codes(
                FitnessReportCredential.read(
                    Fixtures.a2Bytes(), JsonLimits.DEFAULTS.withMaxDepth(3))))
        .containsExactly(v(RESOURCE_LIMIT, "/@context/1/offReport"));
  }

  @ParameterizedTest(name = "§4.1 EC-1: top-level {0} is WRONG_JSON_TYPE at the document")
  @ValueSource(strings = {"[]", "\"x\"", "1", "null", "true"})
  void topLevelNotObject(String text) {
    assertCredential(Fixtures.json(text), v(WRONG_JSON_TYPE, ""));
    assertThat(codes(FitnessReport.read(Fixtures.json(text))))
        .containsExactly(v(WRONG_JSON_TYPE, ""));
  }

  @Test
  @DisplayName("§6.1 AC-7: every required credential member is reported when missing")
  void missingMembers() {
    for (String name :
        new String[] {"@context", "id", "type", "issuer", "validFrom", "credentialSubject"}) {
      assertCredential(without(a2(), "/" + name.replace("~", "~0")), v(MISSING_MEMBER, ""));
    }
    assertThat(FitnessReportCredential.read(without(a2(), "/issuer")).violations().get(0).message())
        .contains("issuer");
  }

  @Test
  @DisplayName("§6.1 AC-8: name and description in the credential payload are UNKNOWN_MEMBER")
  void unknownMembers() {
    JsonValue c = with(with(a2(), "/name", "\"Report\""), "/description", "\"d\"");
    assertCredential(c, v(UNKNOWN_MEMBER, "/name"), v(UNKNOWN_MEMBER, "/description"));
    assertCredential(
        with(a2(), "/credentialSubject/extra", "1"), v(UNKNOWN_MEMBER, "/credentialSubject/extra"));
  }

  @Test
  @DisplayName(
      "§6.1 AC-15: the exact @context is required; member order of the inline object is free")
  void context() {
    JsonValue reordered =
        with(
            a2(),
            "/@context/1",
            "{\"offReport\": {\"@type\": \"@json\", \"@id\":"
                + " \"https://www.open-fitness-framework.org/spec/0.3/report\"},"
                + " \"OffAssetSnapshot\":"
                + " \"https://www.open-fitness-framework.org/spec/0.3/AssetSnapshot\","
                + " \"OffFitnessReportCredential\":"
                + " \"https://www.open-fitness-framework.org/spec/0.3/FitnessReportCredential\"}");
    assertCredential(reordered);
  }

  @ParameterizedTest(name = "§6.1 AC-15 EC-5: @context {0} is INVALID_CONTEXT")
  @ValueSource(
      strings = {
        "swapped",
        "third",
        "single",
        "string",
        "null",
        "http",
        "inlineExtra",
        "inlineChanged"
      })
  void invalidContext(String variant) {
    JsonValue c = a2();
    JsonValue ctx = Fixtures.get(c, "/@context");
    JsonValue vc = Fixtures.get(c, "/@context/0");
    JsonValue inline = Fixtures.get(c, "/@context/1");
    JsonValue changed =
        switch (variant) {
          case "swapped" -> with(with(ctx, "/0", inline), "/1", vc);
          case "third" -> with(ctx, "/2", "\"https://example.org/ctx\"");
          case "single" -> without(ctx, "/1");
          case "string" -> vc;
          case "null" -> Fixtures.json("null");
          case "http" -> with(ctx, "/0", "\"http://www.w3.org/ns/credentials/v2\"");
          case "inlineExtra" -> with(ctx, "/1/extra", "\"x\"");
          default -> with(ctx, "/1/offReport/@type", "\"@JSON\"");
        };
    assertCredential(with(c, "/@context", changed), v(INVALID_CONTEXT, "/@context"));
  }

  @ParameterizedTest(name = "§6.1 AC-16 EC-6: type {0} is INVALID_CREDENTIAL_TYPE")
  @ValueSource(
      strings = {
        "\"OffFitnessReportCredential\"",
        "[\"OffFitnessReportCredential\", \"VerifiableCredential\"]",
        "[\"VerifiableCredential\"]",
        "[\"VerifiableCredential\", \"OffFitnessReportCredential\", \"X\"]",
        "[\"VerifiableCredential\", \"offFitnessReportCredential\"]",
        "null"
      })
  void invalidType(String type) {
    assertCredential(with(a2(), "/type", type), v(INVALID_CREDENTIAL_TYPE, "/type"));
  }

  @Test
  @DisplayName("§6.1 AC-17: report id must be HTTPS without fragment")
  void reportId() {
    assertCredential(
        with(a2(), "/id", "\"https://validator.example/reports/1#x\""),
        v(FRAGMENT_NOT_ALLOWED, "/id"));
    assertCredential(
        with(a2(), "/id", "\"http://validator.example/reports/1\""), v(HTTPS_REQUIRED, "/id"));
    assertCredential(with(a2(), "/id", "\"reports/1\""), v(INVALID_URI, "/id"));
    assertCredential(with(a2(), "/id", "\"urn:uuid:1234\""), v(HTTPS_REQUIRED, "/id"));
    assertCredential(with(a2(), "/id", "42"), v(WRONG_JSON_TYPE, "/id"));
  }

  @Test
  @DisplayName("§6.1 AC-18: issuer must be HTTPS; a fragment is allowed")
  void issuer() {
    assertCredential(with(a2(), "/issuer", "\"https://validator.example/issuer#key-1\""));
    assertCredential(
        with(a2(), "/issuer", "\"http://validator.example/issuer\""), v(HTTPS_REQUIRED, "/issuer"));
    assertCredential(with(a2(), "/issuer", "{}"), v(WRONG_JSON_TYPE, "/issuer"));
  }

  @Test
  @DisplayName("§6.1 AC-19 EC-4: validUntil must be later than validFrom")
  void validity() {
    assertCredential(
        with(a2(), "/validUntil", "\"2026-11-02T10:00:00Z\""), v(VALIDITY_ORDER, "/validUntil"));
    assertCredential(
        with(a2(), "/validUntil", "\"2026-11-01T10:00:00Z\""), v(VALIDITY_ORDER, "/validUntil"));
    assertCredential(with(a2(), "/validUntil", "\"2026-11-02T10:00:01Z\""));
    assertCredential(
        with(a2(), "/validFrom", "\"2026-11-02T10:00:00.5Z\""), v(INVALID_TIMESTAMP, "/validFrom"));
    assertCredential(with(a2(), "/validFrom", "1"), v(WRONG_JSON_TYPE, "/validFrom"));
  }

  @Test
  @DisplayName("§6.1 AC-9 EC-10: validUntil null is WRONG_JSON_TYPE, omitting it is valid")
  void validUntilNull() {
    assertCredential(with(a2(), "/validUntil", "null"), v(WRONG_JSON_TYPE, "/validUntil"));
    JsonValue without = without(a2(), "/validUntil");
    assertCredential(without);
    FitnessReportCredential c = FitnessReportCredential.read(without).value();
    assertThat(c.validUntil()).isNull();
    assertThat(c.toJson()).isEqualTo(without);
  }

  @Test
  @DisplayName("§6.1 AC-20: credentialSubject has exactly id, type OffAssetSnapshot and offReport")
  void credentialSubject() {
    assertCredential(
        with(a2(), "/credentialSubject/type", "\"AssetSnapshot\""),
        v(INVALID_ENUM_VALUE, "/credentialSubject/type"));
    assertCredential(
        with(a2(), "/credentialSubject/type", "[\"OffAssetSnapshot\"]"),
        v(WRONG_JSON_TYPE, "/credentialSubject/type"));
    assertCredential(
        without(a2(), "/credentialSubject/offReport"), v(MISSING_MEMBER, "/credentialSubject"));
    assertCredential(
        with(a2(), "/credentialSubject", "[]"), v(WRONG_JSON_TYPE, "/credentialSubject"));
  }

  @ParameterizedTest(name = "§6.1 AC-20 EC-3: credentialSubject.id {0} is SUBJECT_ID_MISMATCH")
  @ValueSource(
      strings = {
        "https://data.city.example/buildings/snapshots/2026-11-01/",
        "https://DATA.city.example/buildings/snapshots/2026-11-01",
        "https://data.city.example/buildings/snapshots/2026-11-02"
      })
  void subjectIdMismatch(String id) {
    assertCredential(
        with(a2(), "/credentialSubject/id", "\"" + id + "\""),
        v(SUBJECT_ID_MISMATCH, "/credentialSubject/id"));
  }

  @Test
  @DisplayName("§6.1 / §8.3 AC-37: credentialStatus without E4 declaration is UNDECLARED_EXTENSION")
  void credentialStatusUndeclared() {
    assertCredential(
        with(a2(), "/credentialStatus", "{\"type\": \"BitstringStatusListEntry\"}"),
        v(UNDECLARED_EXTENSION, "/credentialStatus"));
    assertCredential(
        with(
            with(a2(), "/credentialStatus", "{}"),
            BODY + "/requiredExtensions",
            "[\"" + Extensions.E1 + "\"]"),
        v(UNSUPPORTED_EXTENSION, BODY + "/requiredExtensions/0"),
        v(UNDECLARED_EXTENSION, "/credentialStatus"));
  }

  @Test
  @DisplayName("§2.2 / §8.3 AC-36: declared credentialStatus is not validated, only unsupported")
  void credentialStatusDeclared() {
    assertCredential(
        with(
            with(a2(), "/credentialStatus", "\"anything\""),
            BODY + "/requiredExtensions",
            "[\"" + Extensions.E4 + "\"]"),
        v(UNSUPPORTED_EXTENSION, BODY + "/requiredExtensions/0"));
  }

  @Test
  @DisplayName("§6.1 AC-2: pointers inside the credential are prefixed with the body pointer")
  void bodyPointers() {
    assertCredential(
        with(a2(), BODY + "/specVersion", "\"0.3\""),
        v(SPEC_VERSION_MISMATCH, BODY + "/specVersion"));
    assertCredential(without(a2(), BODY + "/assertions"), v(MISSING_MEMBER, BODY));
  }

  @Test
  @DisplayName("§6 AC-5 EC-2: many problems are all reported in document order")
  void manyProblems() {
    JsonValue c = without(a2(), "/issuer");
    c = with(c, BODY + "/assertions/0/extra", "true");
    c = with(c, BODY + "/subject/digest/value", "\"ABC\"");
    c = with(c, "/type", "\"x\"");
    c = with(c, "/validUntil", "\"2020-01-01T00:00:00Z\"");
    Validation<FitnessReportCredential> first = FitnessReportCredential.read(c);
    assertThat(codes(first))
        .containsExactly(
            v(MISSING_MEMBER, ""),
            v(INVALID_CREDENTIAL_TYPE, "/type"),
            v(VALIDITY_ORDER, "/validUntil"),
            v(INVALID_DIGEST, BODY + "/subject/digest/value"),
            v(UNKNOWN_MEMBER, BODY + "/assertions/0/extra"));
    assertThat(FitnessReportCredential.read(c).violations()).isEqualTo(first.violations());
  }

  @Test
  @DisplayName("§6 AC-5: at the same pointer violations are ordered by code")
  void sameLocationByCode() {
    // HTTPS_REQUIRED and FRAGMENT_NOT_ALLOWED at /id
    assertCredential(
        with(a2(), "/id", "\"http://validator.example/r#x\""),
        v(FRAGMENT_NOT_ALLOWED, "/id"),
        v(HTTPS_REQUIRED, "/id"));
  }

  @Test
  @DisplayName("§6.1 AC-3: the builder gives the A.2 credential and the same violations as reading")
  void builder() {
    FitnessReportCredential a2 = FitnessReportCredential.read(a2()).value();
    Validation<FitnessReportCredential> built =
        FitnessReportCredential.builder()
            .id(a2.id())
            .issuer(a2.issuer())
            .validFrom(a2.validFrom())
            .validUntil(a2.validUntil())
            .offReport(a2.offReport())
            .build();
    assertThat(built.value()).isEqualTo(a2);
    assertThat(built.value().toJson()).isEqualTo(a2());

    Validation<FitnessReportCredential> bad =
        FitnessReportCredential.builder()
            .id("https://validator.example/reports/1#frag")
            .validFrom(a2.validFrom())
            .validUntil(a2.validFrom())
            .offReport(a2.offReport())
            .build();
    JsonValue equivalent =
        with(
            with(without(a2(), "/issuer"), "/id", "\"https://validator.example/reports/1#frag\""),
            "/validUntil",
            "\"2026-11-02T10:00:00Z\"");
    assertThat(codes(bad))
        .containsExactly(
            v(MISSING_MEMBER, ""), v(FRAGMENT_NOT_ALLOWED, "/id"), v(VALIDITY_ORDER, "/validUntil"))
        .isEqualTo(codes(FitnessReportCredential.read(equivalent)));
    assertThat(codes(FitnessReportCredential.builder().build()))
        .containsExactly(
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, ""),
            v(MISSING_MEMBER, "/credentialSubject"),
            v(MISSING_MEMBER, "/credentialSubject"));
  }

  @Test
  @DisplayName("§4.2 AC-3: a builder instant with fractional seconds is INVALID_TIMESTAMP")
  void builderFractionalInstant() {
    FitnessReportCredential a2 = FitnessReportCredential.read(a2()).value();
    Validation<FitnessReportCredential> built =
        FitnessReportCredential.builder()
            .id(a2.id())
            .issuer(a2.issuer())
            .validFrom(Instant.parse("2026-11-02T10:00:00.5Z"))
            .offReport(a2.offReport())
            .build();
    assertThat(codes(built)).containsExactly(v(INVALID_TIMESTAMP, "/validFrom"));
  }

  @Test
  @DisplayName("§6.1 AC-3: the constructor refuses invalid components")
  void constructor() {
    FitnessReportCredential a2 = FitnessReportCredential.read(a2()).value();
    org.assertj.core.api.Assertions.assertThatThrownBy(() ->
            new FitnessReportCredential(
                "https://x.example/r#f", a2.issuer(), a2.validFrom(), null, a2.offReport()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("FRAGMENT_NOT_ALLOWED");
    assertThat(
            new FitnessReportCredential(
                    a2.id(), a2.issuer(), a2.validFrom(), a2.validUntil(), a2.offReport())
                .equals(a2))
        .isTrue();
  }
}
