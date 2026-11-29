package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openfitnessframework.off.core.ViolationCode;

/** {@code verify} (AC-12, AC-13, EC-5). */
class VerifyCommandTest {

  private static final String SAMPLE = "verify-valid";

  @TempDir Path tmp;

  private Cases.Run verify(byte[] report, byte[] policy) {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.input("report", builder.add(Cases.REPORT_ID, "report.jwt", report));
    builder.input("trustPolicy", builder.add(Cases.POLICY_ID, "trust-policy.json", policy));
    return Cases.command("verify", builder.build(), tmp.resolve("result.json"));
  }

  private static String policy() {
    return new String(Cases.sampleFile(SAMPLE, "trust-policy.json"), StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName("AC-13: an invalid policy gives POLICY_UNAVAILABLE with the policy's details")
  void invalidPolicy() {
    Cases.Run run =
        verify(
            Cases.sampleFile(SAMPLE, "report.jwt"),
            policy().replace("\"type\": \"TrustPolicy\"", "\"type\": \"Policy\"").getBytes(UTF8));
    assertThat(run.exit()).as(run.stderr()).isZero();
    assertThat(run.text())
        .isEqualTo(
            "{\"accepted\":false,\"details\":[{\"code\":\"INVALID_ENUM_VALUE\",\"pointer\":"
                + "\"/type\"}],\"reasons\":[\"POLICY_UNAVAILABLE\"]}");
  }

  @Test
  @DisplayName("AC-13: a policy that is not JSON gives POLICY_UNAVAILABLE")
  void policyNotJson() {
    Cases.Run run = verify(Cases.sampleFile(SAMPLE, "report.jwt"), "{".getBytes(UTF8));
    assertThat(run.text()).contains("\"reasons\":[\"POLICY_UNAVAILABLE\"]").contains("JSON_SYNTAX");
  }

  @Test
  @DisplayName("AC-12: a policy without the issuer's key gives UNTRUSTED_ISSUER (UNKNOWN_KEY)")
  void unknownKey() {
    Cases.Run run =
        verify(
            Cases.sampleFile(SAMPLE, "report.jwt"),
            policy().replace("issuer#key-1", "issuer#key-9").getBytes(UTF8));
    assertThat(run.text())
        .isEqualTo(
            "{\"accepted\":false,\"details\":[{\"code\":\"UNKNOWN_KEY\",\"pointer\":\"\"}],"
                + "\"reasons\":[\"UNTRUSTED_ISSUER\"]}");
  }

  @Test
  @DisplayName("AC-12: bytes that are no JWS give INVALID_SIGNATURE (MALFORMED_JWS)")
  void malformed() {
    Cases.Run run = verify("not a jws".getBytes(UTF8), policy().getBytes(UTF8));
    assertThat(run.text())
        .isEqualTo(
            "{\"accepted\":false,\"details\":[{\"code\":\"MALFORMED_JWS\",\"pointer\":\"\"}],"
                + "\"reasons\":[\"INVALID_SIGNATURE\"]}");
  }

  @Test
  @DisplayName("AC-3: a missing trustPolicy input is exit 2")
  void missingPolicy() {
    Cases.Builder builder = new Cases.Builder(tmp.resolve("case"));
    builder.input("report", builder.addSample(SAMPLE, Cases.REPORT_ID, "report.jwt"));
    Cases.Run run = Cases.command("verify", builder.build(), tmp.resolve("r.json"));
    assertThat(run.exit()).isEqualTo(Adapter.EXIT_USAGE);
    assertThat(run.stderr()).contains("/inputs/trustPolicy is missing");
  }

  @ParameterizedTest(name = "AC-12: {0} maps to {1}")
  @CsvSource({
    "MALFORMED_JWS, INVALID_SIGNATURE",
    "INVALID_HEADER, INVALID_SIGNATURE",
    "UNSUPPORTED_ALGORITHM, INVALID_SIGNATURE",
    "INVALID_SIGNATURE, INVALID_SIGNATURE",
    "UNKNOWN_KEY, UNTRUSTED_ISSUER",
    "RESOURCE_LIMIT, RESOURCE_LIMIT",
    "VALIDITY_ORDER, INVALID_TIME",
    "UNSUPPORTED_EXTENSION, UNSUPPORTED_EXTENSION",
    "MISSING_MEMBER, INVALID_VALUE",
    "JSON_SYNTAX, INVALID_VALUE",
    "INVALID_URI, INVALID_VALUE"
  })
  void mapping(ViolationCode code, String reason) {
    assertThat(VerifyCommand.reasonCode(code)).isEqualTo(reason);
  }

  private static final java.nio.charset.Charset UTF8 = StandardCharsets.UTF_8;
}
