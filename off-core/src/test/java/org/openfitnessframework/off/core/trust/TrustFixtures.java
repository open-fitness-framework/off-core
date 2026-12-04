package org.openfitnessframework.off.core.trust;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.TrustPolicy;

/** Fixtures of the trust tests: Appendix A.1–A.3 and small variants written as JSON. */
final class TrustFixtures {

  static final String ISSUER = "https://validator.example/issuer";
  static final String OTHER = "https://other.example/issuer";
  static final String KID = "https://validator.example/issuer#key-1";
  static final String OTHER_KID = "https://other.example/issuer#key-1";

  /** The test key 1 public coordinates (TEST ONLY, PROJ-6). */
  static final String X1 = "tDY5NpuD_SyaEAeVF-s-hpVtafsANDxg4cdkh32kGEg";

  static final String Y1 = "H-1UUJKIPjH8ygGsZR5YS1Yiqm_E3DhThwf-sZRlhYk";

  /** The on-curve key of the A.3 fixture. */
  static final String X3 = "AtzLA5IfVAFhImVEhK9-bKKBikaQNRimYcydL-Fntuo";

  static final String Y3 = "GvViwnnI1qk1rWao51WAz3Y6FZtC1Z6r0eoCuUCQYco";

  /** The method of A.2. */
  static final String M1 =
      "{\"id\":\"https://validator.example/methods/buildings-check/3\",\"digest\":{\"algorithm\":"
          + "\"sha-256\",\"value\":"
          + "\"643c23bbf25fb3f7fe72fa50325d8b05dad77e68d45f28b5df789e9009e88b6f\"}}";

  /** Another method. */
  static final String M2 = ref("https://validator.example/methods/other/1", 'a');

  /** The same id as M1 with another digest. */
  static final String M1_OTHER_DIGEST =
      ref("https://validator.example/methods/buildings-check/3", 'b');

  static final String DEF_SCHEMA =
      "{\"id\":\"https://defs.example.org/off/schema-conformity/1.0\",\"digest\":{\"algorithm\":"
          + "\"sha-256\",\"value\":"
          + "\"5be516a6a8c62a9050c1df907e0a77f6558cf4ffc28638014cb3568a15490440\"}}";

  static final String DEF_HEIGHT =
      "{\"id\":\"https://defs.example.org/off/attribute-completeness/1.0\",\"digest\":{"
          + "\"algorithm\":\"sha-256\",\"value\":"
          + "\"9e340e47f8506722efb2eefaaa32318c642d6de205d78f2c06b2e82b14ff336a\"}}";

  /** The A.2 assessment ended at 2026-11-02T09:58:12Z. */
  static final Instant ENDED = Instant.parse("2026-11-02T09:58:12Z");

  static final Instant EVALUATED = Instant.parse("2026-11-28T12:00:00Z");

  private TrustFixtures() {}

  static String ref(String id, char hex) {
    return "{\"id\":\""
        + id
        + "\",\"digest\":{\"algorithm\":\"sha-256\",\"value\":\""
        + String.valueOf(hex).repeat(64)
        + "\"}}";
  }

  static ArtifactRef artifactRef(String json) {
    return ArtifactRef.read(json(json)).value();
  }

  static byte[] bytes(String resource) {
    try (InputStream in =
        Objects.requireNonNull(TrustFixtures.class.getResourceAsStream(resource), resource)) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  /** A trusted-issuer entry as JSON. */
  static String issuer(String issuer, String kid, String x, String y, String... definitions) {
    return "{\"issuer\":\""
        + issuer
        + "\",\"keys\":[{\"id\":\""
        + kid
        + "\",\"algorithm\":\"ES256\",\"key\":{\"kty\":\"EC\",\"crv\":\"P-256\",\"x\":\""
        + x
        + "\",\"y\":\""
        + y
        + "\"}}],\"allowedDefinitions\":["
        + String.join(",", definitions)
        + "]}";
  }

  /** The A.2 issuer with both A.2 definitions. */
  static String a2Issuer() {
    return issuer(ISSUER, KID, X3, Y3, DEF_SCHEMA, DEF_HEIGHT);
  }

  /**
   * A policy with these trusted-issuer entries and extra members (JSON members without braces, e.g.
   * {@code "maxAssessmentAgeSeconds": 10}).
   */
  static TrustPolicy policy(String extraMembers, String... trustedIssuers) {
    String text =
        "{\"specVersion\":\"0.3-draft\",\"type\":\"TrustPolicy\","
            + "\"id\":\"https://city.example/policies/test\",\"version\":\"1\","
            + "\"trustedIssuers\":["
            + String.join(",", trustedIssuers)
            + "]"
            + (extraMembers.isEmpty() ? "" : "," + extraMembers)
            + "}";
    return TrustPolicy.read(json(text)).value();
  }

  /** A policy trusting only the A.2 issuer, with extra members. */
  static TrustPolicy policy(String extraMembers) {
    return policy(extraMembers, a2Issuer());
  }

  /** Appendix A.3 with the on-curve key (PROJ-15 fixture). */
  static TrustPolicy a3() {
    return TrustPolicy.read(bytes("/spec/a3-trust-policy-on-curve-key.json")).value();
  }

  /** Appendix A.1. */
  static FitnessProfile a1() {
    return FitnessProfile.read(bytes("/spec/a1-profile.json")).value();
  }

  /** The A.1 height requirement with these evidence constraints ({@code null}: absent). */
  static Requirement requirement(@Nullable String evidence) {
    Requirement height = a1().requirements().get(1);
    Map<String, JsonValue> members = new LinkedHashMap<>(height.toJson().members());
    members.remove("evidence");
    if (evidence != null) {
      members.put("evidence", json(evidence));
    }
    return Requirement.read(new JsonObject(members)).value();
  }

  /** Appendix A.2 as credential. */
  static FitnessReportCredential a2() {
    return FitnessReportCredential.read(bytes("/spec/a2-report-credential.json")).value();
  }

  /** A.2 with another issuer, method (JSON) and endedAt. */
  static FitnessReportCredential credential(String issuer, String method, String endedAt) {
    JsonObject root = a2().toJson();
    JsonObject subject = (JsonObject) member(root, "credentialSubject");
    JsonObject body = (JsonObject) member(subject, "offReport");
    JsonObject assessment = (JsonObject) member(body, "assessment");
    assessment = put(assessment, "method", json(method));
    assessment = put(assessment, "endedAt", json("\"" + endedAt + "\""));
    body = put(body, "assessment", assessment);
    if (Instant.parse(endedAt).isAfter(a2().offReport().issuedAt())) {
      // §6.2 (off-specification#33): endedAt <= issuedAt is a rule of the report body
      body = put(body, "issuedAt", json("\"" + endedAt + "\""));
    }
    subject = put(subject, "offReport", body);
    root = put(root, "credentialSubject", subject);
    root = put(root, "issuer", json("\"" + issuer + "\""));
    return FitnessReportCredential.read(root).value();
  }

  /** A.2 with another method. */
  static FitnessReportCredential withMethod(String method) {
    return credential(ISSUER, method, "2026-11-02T09:58:12Z");
  }

  /** A.2 with another endedAt. */
  static FitnessReportCredential endedAt(String endedAt) {
    return credential(ISSUER, M1, endedAt);
  }

  /** A.2 with another issuer. */
  static FitnessReportCredential withIssuer(String issuer) {
    return credential(issuer, M1, "2026-11-02T09:58:12Z");
  }

  static AssertionRecord record(FitnessReportCredential credential, int index) {
    return credential.offReport().assertions().get(index);
  }

  private static JsonValue member(JsonObject object, String name) {
    return Objects.requireNonNull(object.members().get(name), name);
  }

  private static JsonObject put(JsonObject object, String name, JsonValue value) {
    Map<String, JsonValue> members = new LinkedHashMap<>(object.members());
    members.put(name, value);
    return new JsonObject(members);
  }
}
