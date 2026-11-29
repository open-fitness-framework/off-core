package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.jwk.ECKey;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.trust.TrustPolicies;

/** The sample cases of the adapter's test resources (AC-20, AC-21). */
class SampleCasesTest {

  @TempDir Path tmp;

  @ParameterizedTest(name = "AC-20: sample case {0} gives the expected result file and exit 0")
  @ValueSource(
      strings = {
        "evaluate-appendix-a",
        "verify-valid",
        "verify-tampered",
        "verify-alg-none",
        "validate-profile-valid",
        "validate-profile-invalid",
        "validate-credential-as-report"
      })
  void sampleCase(String name) {
    Cases.Run run = Cases.command(command(name), Cases.sample(name), tmp.resolve("result.json"));

    assertThat(run.exit()).as(run.stderr()).isZero();
    assertThat(run.stdout()).isEmpty();
    assertThat(run.text()).isEqualTo(new String(Cases.expected(name), StandardCharsets.UTF_8));
  }

  @ParameterizedTest(
      name = "AC-21: sample case {0} is byte-identical twice, in any locale and zone")
  @ValueSource(
      strings = {
        "evaluate-appendix-a",
        "verify-valid",
        "verify-tampered",
        "validate-profile-invalid",
        "validate-credential-as-report"
      })
  void deterministic(String name) {
    byte[] first = Cases.command(command(name), Cases.sample(name), tmp.resolve("a.json")).result();
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"));
      TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
      byte[] second =
          Cases.command(command(name), Cases.sample(name), tmp.resolve("b.json")).result();
      assertThat(second).isEqualTo(first);
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }

  @Test
  @DisplayName(
      "AC-20, AC-10: Appendix A gives the A.5 decision with the adapter's id, time, evaluator")
  void appendixA() {
    Cases.Run run =
        Cases.command("evaluate", Cases.sample("evaluate-appendix-a"), tmp.resolve("d.json"));
    JsonObject decision = object(run.result());

    JsonObject a5 =
        object(Cases.bytes(Cases.resource("/expected").resolve("appendix-a-a5-decision.json")));
    assertThat(without(decision, "id", "decidedAt", "evaluator"))
        .isEqualTo(without(a5, "id", "decidedAt", "evaluator"));
    assertThat(decision.get("id").orElseThrow())
        .hasToString(
            "JsonString[value=urn:off-core:decision:"
                + "e059464a7f97c0e33f6837c2059c31982dc8cfd18fc2c8b0caffe9a45298c9b2]");
    assertThat(text(decision, "decidedAt")).isEqualTo("2026-11-28T12:00:00Z");
    assertThat(text(decision, "result")).isEqualTo("FIT");
    JsonObject evaluator = (JsonObject) decision.get("evaluator").orElseThrow();
    assertThat(text(evaluator, "id")).isEqualTo("urn:off-core:conformance-adapter");
    assertThat(text(evaluator, "version")).isEqualTo(AdapterVersion.VERSION);
    assertThat(run.result()).isEqualTo(Jcs.write(decision).value());
  }

  @Test
  @DisplayName("AC-20, AC-15: the sign case gives a JWS that Nimbus and off-core verify")
  void sign() throws Exception {
    Cases.Run run =
        Cases.command("sign", Cases.sample("sign-appendix-a"), tmp.resolve("report.jwt"));
    assertThat(run.exit()).as(run.stderr()).isZero();
    assertThat(run.stdout()).isEmpty();
    byte[] jws = run.result();

    // Nimbus, independent of off-core
    JWSObject parsed = JWSObject.parse(new String(jws, StandardCharsets.US_ASCII));
    assertThat(parsed.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
    assertThat(parsed.getHeader().getKeyID()).isEqualTo("https://validator.example/issuer#key-1");
    ECKey key =
        ECKey.parse(
            new String(
                Cases.sampleFile("sign-appendix-a", "keys/TEST-ONLY-issuer.private.jwk.json"),
                StandardCharsets.UTF_8));
    assertThat(parsed.verify(new ECDSAVerifier(key.toECPublicKey()))).isTrue();

    // off-core with the Appendix A policy: the same credential as the committed one
    TrustPolicy policy =
        TrustPolicy.read(Cases.sampleFile("verify-valid", "trust-policy.json")).value();
    Validation<VerifiedReport> verified =
        ReportVerifier.verify(jws, TrustPolicies.keyLookup(policy));
    assertThat(verified.violations()).isEmpty();
    FitnessReportCredential expected =
        FitnessReportCredential.read(
                Cases.sampleFile("validate-credential-as-report", "report.credential.json"))
            .value();
    assertThat(verified.value().credential()).isEqualTo(expected);

    // AC-21: signing again gives another signature over the same signing input
    byte[] again =
        Cases.command("sign", Cases.sample("sign-appendix-a"), tmp.resolve("again.jwt")).result();
    String input = new String(jws, StandardCharsets.US_ASCII);
    String inputAgain = new String(again, StandardCharsets.US_ASCII);
    assertThat(inputAgain.substring(0, inputAgain.lastIndexOf('.')))
        .isEqualTo(input.substring(0, input.lastIndexOf('.')));
    assertThat(ReportVerifier.verify(again, TrustPolicies.keyLookup(policy)).isValid()).isTrue();
  }

  @Test
  @DisplayName("AC-6: --pretty indents the same JSON; without it the result is JCS")
  void pretty() {
    Path caseDir = Cases.sample("evaluate-appendix-a");
    byte[] jcs = Cases.command("evaluate", caseDir, tmp.resolve("jcs.json")).result();
    Cases.Run pretty = Cases.command("evaluate", caseDir, tmp.resolve("pretty.json"), "--pretty");

    assertThat(pretty.exit()).isZero();
    assertThat(pretty.text()).startsWith("{\n  \"decidedAt\": \"2026-11-28T12:00:00Z\",\n");
    assertThat(Jcs.write(OffJson.parse(pretty.result()).value()).value()).isEqualTo(jcs);
    assertThat(jcs[0]).isEqualTo((byte) '{');
    assertThat(jcs[jcs.length - 1]).isEqualTo((byte) '}');
  }

  static String command(String sample) {
    return sample.substring(0, sample.indexOf('-'));
  }

  static JsonObject object(byte[] bytes) {
    return (JsonObject) OffJson.parse(bytes).value();
  }

  static String text(JsonObject object, String name) {
    return ((org.openfitnessframework.off.core.json.JsonString) object.get(name).orElseThrow())
        .value();
  }

  static JsonObject without(JsonObject object, String... names) {
    Map<String, JsonValue> members = new LinkedHashMap<>(object.members());
    List.of(names).forEach(members::remove);
    return new JsonObject(members);
  }
}
