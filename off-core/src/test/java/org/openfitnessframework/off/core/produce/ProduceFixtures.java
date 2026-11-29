package org.openfitnessframework.off.core.produce;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.jose.Signer;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.EvidenceItem;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.Requirement;

/**
 * Fixtures of the producer helper tests (PROJ-11): Appendix A.1–A.3 with the A.6 definitions as own
 * fixtures (re-pinned, as in the PROJ-10 tests), test key 1 and small helpers.
 */
final class ProduceFixtures {

  static final String ISSUER = "https://validator.example/issuer";
  static final String KID = "https://validator.example/issuer#key-1";
  static final String X3 = "AtzLA5IfVAFhImVEhK9-bKKBikaQNRimYcydL-Fntuo";
  static final String Y3 = "GvViwnnI1qk1rWao51WAz3Y6FZtC1Z6r0eoCuUCQYco";
  static final String X1 = "tDY5NpuD_SyaEAeVF-s-hpVtafsANDxg4cdkh32kGEg";
  static final String Y1 = "H-1UUJKIPjH8ygGsZR5YS1Yiqm_E3DhThwf-sZRlhYk";
  static final String REPORT_ID = "https://validator.example/reports/2026-0042";
  static final String REPORT_JWS_ID = "https://validator.example/reports/2026-0042.jwt";
  static final String PROFILE_ID = "https://profiles.example.org/building-heights/1.0.0.json";
  static final String POLICY_ID = "https://city.example/policies/off/3.json";
  static final String REQUEST_ID = "https://city.example/evaluations/2026-11-28-1.json";
  static final Instant EVALUATED_AT = Instant.parse("2026-11-28T12:00:00Z");
  static final Instant VALID_FROM = Instant.parse("2026-11-02T10:00:00Z");
  static final Instant VALID_UNTIL = Instant.parse("2027-11-02T10:00:00Z");
  static final String UNITLESS = "http://qudt.org/vocab/unit/UNITLESS";
  static final String CONFORMITY_ID = "https://defs.example.org/off/schema-conformity/1.0";
  static final String COMPLETENESS_ID = "https://defs.example.org/off/attribute-completeness/1.0";
  static final String A1_CONFORMITY_DIGEST =
      "5be516a6a8c62a9050c1df907e0a77f6558cf4ffc28638014cb3568a15490440";
  static final String A1_COMPLETENESS_DIGEST =
      "9e340e47f8506722efb2eefaaa32318c642d6de205d78f2c06b2e82b14ff336a";

  private ProduceFixtures() {}

  static byte[] resource(String name) {
    try (InputStream in =
        Objects.requireNonNull(ProduceFixtures.class.getResourceAsStream(name), name)) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  static byte[] jcs(JsonValue tree) {
    return Jcs.write(tree).value();
  }

  static String text(byte[] bytes) {
    return new String(bytes, StandardCharsets.UTF_8);
  }

  static <T> T valid(Validation<T> v) {
    if (!v.isValid()) {
      throw new AssertionError(v.violations().toString());
    }
    return v.value();
  }

  static List<String> codesAndPointers(List<Violation> violations) {
    return violations.stream().map(v -> v.code().name() + " " + v.pointer()).toList();
  }

  /** A.6 schema conformity (test), as an own fixture. */
  static JsonObject conformity() {
    return (JsonObject)
        json(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\", \"id\": \""
                + CONFORMITY_ID
                + "\", \"version\": \"1.0.0\", \"kind\": \"test\", \"name\": \"Schema"
                + " conformity\", \"assessedProperty\": \"The snapshot conforms to a schema.\","
                + " \"parameterSchema\": {\"type\": \"object\", \"required\": [\"schema\"],"
                + " \"additionalProperties\": false, \"properties\": {\"schema\": {\"type\":"
                + " \"object\", \"required\": [\"id\", \"digest\"]}}}, \"interpretation\":"
                + " \"Passed if every feature validates.\", \"indeterminateCases\": []}");
  }

  /** A.6 attribute completeness (measurement), as an own fixture. */
  static JsonObject completeness() {
    return (JsonObject)
        json(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\", \"id\": \""
                + COMPLETENESS_ID
                + "\", \"version\": \"1.0.0\", \"kind\": \"measurement\", \"name\": \"Attribute"
                + " completeness\", \"assessedProperty\": \"Share of eligible records.\","
                + " \"parameterSchema\": {\"type\": \"object\", \"required\": [\"attribute\"],"
                + " \"additionalProperties\": false, \"properties\": {\"attribute\": {\"type\":"
                + " \"string\", \"minLength\": 1}}}, \"interpretation\": \"present / eligible.\","
                + " \"indeterminateCases\": [], \"valueType\": \"decimal\", \"unit\": \""
                + UNITLESS
                + "\", \"range\": {\"minimum\": {\"type\": \"decimal\", \"value\": \"0\","
                + " \"unit\": \""
                + UNITLESS
                + "\"}, \"maximum\": {\"type\": \"decimal\", \"value\": \"1\", \"unit\": \""
                + UNITLESS
                + "\"}}, \"requiredDetails\": {\"eligibleRecords\": \"Eligible records.\","
                + " \"presentRecords\": \"Records with the attribute.\"}}");
  }

  static ArtifactRef conformityRef() {
    return new ArtifactRef(CONFORMITY_ID, Digests.sha256(jcs(conformity())));
  }

  static ArtifactRef completenessRef() {
    return new ArtifactRef(COMPLETENESS_ID, Digests.sha256(jcs(completeness())));
  }

  static SupportedDefinitions definitions() {
    return valid(
        SupportedDefinitions.build(
            List.of(
                DefinitionEntry.genericOnly(conformityRef(), jcs(conformity())),
                DefinitionEntry.genericOnly(completenessRef(), jcs(completeness())))));
  }

  /** Replaces the A.1 definition digests with the digests of the fixtures. */
  static JsonValue repin(JsonValue tree) {
    String text =
        text(jcs(tree))
            .replace(A1_CONFORMITY_DIGEST, conformityRef().digest().value())
            .replace(A1_COMPLETENESS_DIGEST, completenessRef().digest().value());
    return json(text);
  }

  /** A.1 re-pinned, as JCS bytes. */
  static byte[] profileBytes() {
    return jcs(repin(OffJson.parse(resource("/spec/a1-profile.json")).value()));
  }

  static FitnessProfile profile() {
    return valid(FitnessProfile.read(profileBytes()));
  }

  static Requirement requirement(int index) {
    return profile().requirements().get(index);
  }

  /** A.3 with test key 1, re-pinned, as JCS bytes. */
  static byte[] policyBytes() {
    String text = text(resource("/spec/a3-trust-policy-on-curve-key.json"));
    return jcs(repin(json(text.replace(X3, X1).replace(Y3, Y1))));
  }

  /** A.2 re-pinned, the credential. */
  static FitnessReportCredential a2() {
    return valid(
        FitnessReportCredential.read(
            jcs(repin(OffJson.parse(resource("/spec/a2-report-credential.json")).value()))));
  }

  /** The A.2 report body. */
  static FitnessReport body() {
    return a2().offReport();
  }

  static EvidenceItem logEvidence() {
    return body().evidence().getFirst();
  }

  static SoftwareSigner signer(int n) {
    JsonObject keyFile =
        (JsonObject) OffJson.parse(resource("/keys/test-key-" + n + ".json")).value();
    JsonValue jwk = Objects.requireNonNull(keyFile.members().get("jwk"));
    return SoftwareSigner.fromJwk(text(jcs(jwk)));
  }

  /** The A.2 body signed with test key 1 under the A.3 key id. */
  static IssuedReport issued(FitnessReport body) {
    return valid(
        ReportIssuer.issue(
            body, REPORT_ID, ISSUER, VALID_FROM, VALID_UNTIL, signer(1), KID, REPORT_JWS_ID));
  }

  /** A signer that counts its calls. */
  static final class CountingSigner implements Signer {
    final Signer delegate;
    final AtomicInteger calls = new AtomicInteger();

    CountingSigner(Signer delegate) {
      this.delegate = delegate;
    }

    @Override
    public ECPublicKey publicKey() {
      return delegate.publicKey();
    }

    @Override
    public byte[] sign(byte[] signingInput) {
      calls.incrementAndGet();
      return delegate.sign(signingInput);
    }
  }
}
