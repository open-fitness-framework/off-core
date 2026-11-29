package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.EVALUATED_AT;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.POLICY_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.PROFILE_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REPORT_JWS_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REQUEST_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.body;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.codesAndPointers;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.issued;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.policyBytes;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.profileBytes;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.valid;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.Scope;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;

/** Assembling a request (AC-9 – AC-11, EC-6). */
class RequestAssemblerTest {

  static final byte[] REPORT_B = "not even a JWS".getBytes(StandardCharsets.UTF_8);
  static final String REPORT_B_ID = "https://other.example/reports/b.jwt";

  static ArtifactBytes profile() {
    return ArtifactBytes.of(PROFILE_ID, profileBytes());
  }

  static ArtifactBytes policy() {
    return ArtifactBytes.of(POLICY_ID, policyBytes());
  }

  static Validation<AssembledRequest> assemble(
      ArtifactBytes profile, ArtifactBytes policy, List<ArtifactBytes> reports) {
    return RequestAssembler.assemble(
        REQUEST_ID, body().subject(), Scope.WHOLE, EVALUATED_AT, profile, policy, reports);
  }

  static byte[] read(ArtifactResolver resolver, ArtifactRef ref) throws IOException {
    ArtifactResolver.Lookup lookup = resolver.lookup(ref);
    assertThat(lookup).as(ref.id()).isInstanceOf(ArtifactResolver.Found.class);
    try (InputStream in = ((ArtifactResolver.Found) lookup).stream()) {
      return in.readAllBytes();
    }
  }

  @Test
  @DisplayName("§9 AC-9 / AC-10: ArtifactRefs, order, purpose, no requiredExtensions")
  void assembles() {
    byte[] jws = issued(body()).jws();
    AssembledRequest assembled =
        valid(
            assemble(
                profile(),
                policy(),
                List.of(
                    ArtifactBytes.of(REPORT_JWS_ID, jws),
                    ArtifactBytes.of(REPORT_B_ID, REPORT_B))));
    EvaluationRequest r = assembled.request();
    assertThat(r.id()).isEqualTo(REQUEST_ID);
    assertThat(r.subject()).isEqualTo(body().subject());
    assertThat(r.scope()).isEqualTo(Scope.WHOLE);
    assertThat(r.evaluatedAt()).isEqualTo(EVALUATED_AT);
    assertThat(r.purpose()).isEqualTo("https://purposes.example.org/3d-city-model");
    assertThat(r.profile()).isEqualTo(new ArtifactRef(PROFILE_ID, Digests.sha256(profileBytes())));
    assertThat(r.trustPolicy())
        .isEqualTo(new ArtifactRef(POLICY_ID, Digests.sha256(policyBytes())));
    assertThat(r.reportResources())
        .containsExactly(
            new ArtifactRef(REPORT_JWS_ID, Digests.sha256(jws)),
            new ArtifactRef(REPORT_B_ID, Digests.sha256(REPORT_B)));
    assertThat(r.requiredExtensions()).isNull();
    assertThat(r.toJson().members()).doesNotContainKey("requiredExtensions");
    byte[] requestBytes = Jcs.write(r).value();
    assertThat(assembled.ref())
        .isEqualTo(new ArtifactRef(REQUEST_ID, Digests.sha256(requestBytes)));
  }

  @Test
  @DisplayName("§9 AC-9: the in-memory resolver holds profile, policy, reports and the request")
  void resolver() throws IOException {
    byte[] jws = issued(body()).jws();
    AssembledRequest assembled =
        valid(
            assemble(
                profile(),
                policy(),
                List.of(
                    ArtifactBytes.of(REPORT_JWS_ID, jws),
                    ArtifactBytes.of(REPORT_B_ID, REPORT_B))));
    ArtifactResolver resolver = assembled.resolver();
    EvaluationRequest r = assembled.request();
    assertThat(read(resolver, r.profile())).isEqualTo(profileBytes());
    assertThat(read(resolver, r.trustPolicy())).isEqualTo(policyBytes());
    assertThat(read(resolver, r.reportResources().get(0))).isEqualTo(jws);
    assertThat(read(resolver, r.reportResources().get(1))).isEqualTo(REPORT_B);
    assertThat(read(resolver, assembled.ref())).isEqualTo(Jcs.write(r).value());
    assertThat(resolver.lookup(new ArtifactRef(PROFILE_ID, Digests.sha256(REPORT_B))))
        .isInstanceOf(ArtifactResolver.Missing.class);
  }

  @Test
  @DisplayName("§9 EC-6: the same report bytes twice keep both ArtifactRefs; no reports is allowed")
  void duplicatesAndEmpty() {
    ArtifactBytes report = ArtifactBytes.of(REPORT_B_ID, REPORT_B);
    EvaluationRequest r = valid(assemble(profile(), policy(), List.of(report, report))).request();
    assertThat(r.reportResources()).hasSize(2);
    assertThat(r.reportResources().get(0)).isEqualTo(r.reportResources().get(1));
    assertThat(valid(assemble(profile(), policy(), List.of())).request().reportResources())
        .isEmpty();
  }

  @Test
  @DisplayName("§9 AC-11: invalid profile and policy, pointers prefixed with the role")
  void invalidInputs() {
    ArtifactBytes badProfile =
        ArtifactBytes.of(
            PROFILE_ID, "{\"specVersion\": \"0.3-draft\"}".getBytes(StandardCharsets.UTF_8));
    ArtifactBytes badPolicy = ArtifactBytes.of(POLICY_ID, "[1,".getBytes(StandardCharsets.UTF_8));
    Validation<AssembledRequest> result = assemble(badProfile, badPolicy, List.of());
    assertThat(result.isValid()).isFalse();
    assertThat(result.violations())
        .allMatch(
            v -> v.pointer().startsWith("/profile") || v.pointer().startsWith("/trustPolicy"));
    assertThat(codesAndPointers(result.violations())).contains("MISSING_MEMBER /profile");
    assertThat(result.violations()).anyMatch(v -> v.pointer().startsWith("/trustPolicy"));

    Validation<AssembledRequest> onlyPolicy =
        assemble(profile(), ArtifactBytes.of(POLICY_ID, profileBytes()), List.of());
    assertThat(onlyPolicy.violations())
        .isNotEmpty()
        .allMatch(v -> v.pointer().startsWith("/trustPolicy"));
  }

  @Test
  @DisplayName("§9 AC-11: report bytes are not inspected")
  void reportsNotInspected() {
    assertThat(
            assemble(profile(), policy(), List.of(ArtifactBytes.of(REPORT_B_ID, new byte[0])))
                .isValid())
        .isTrue();
  }

  @Test
  @DisplayName("§9: invalid ids and times are violations with pointers into the request")
  void invalidRequest() {
    Validation<AssembledRequest> result =
        RequestAssembler.assemble(
            "not a uri",
            body().subject(),
            Scope.WHOLE,
            EVALUATED_AT.plusMillis(5),
            ArtifactBytes.of("not a uri", profileBytes()),
            policy(),
            List.of(ArtifactBytes.of("relative", REPORT_B)));
    assertThat(codesAndPointers(result.violations()))
        .contains(
            "INVALID_URI /profile/id",
            "INVALID_TIMESTAMP /evaluatedAt",
            "INVALID_URI /reportResources/0/id");
    assertThat(codesAndPointers(result.violations())).contains("INVALID_URI /id");
  }

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName("Programming errors: null arguments are rejected")
  void nulls() {
    assertThatNullPointerException().isThrownBy(() -> assemble(null, policy(), List.of()));
    assertThatNullPointerException().isThrownBy(() -> assemble(profile(), null, List.of()));
    assertThatNullPointerException().isThrownBy(() -> assemble(profile(), policy(), null));
    List<ArtifactBytes> withNull = new java.util.ArrayList<>();
    withNull.add(null);
    assertThatNullPointerException().isThrownBy(() -> assemble(profile(), policy(), withNull));
    assertThatNullPointerException()
        .isThrownBy(() ->
            RequestAssembler.assemble(
                null, body().subject(), Scope.WHOLE, EVALUATED_AT, profile(), policy(), List.of()));
  }

  @Test
  @DisplayName("ArtifactBytes: copies, digest, equality and toString")
  void artifactBytes() {
    byte[] bytes = {1, 2, 3};
    ArtifactBytes a = ArtifactBytes.of("urn:x", bytes);
    bytes[0] = 9;
    assertThat(a.bytes()).containsExactly(1, 2, 3);
    a.bytes()[1] = 9;
    assertThat(a.bytes()).containsExactly(1, 2, 3);
    assertThat(a.digest()).isEqualTo(Digests.sha256(new byte[] {1, 2, 3}));
    assertThat(a).isEqualTo(ArtifactBytes.of("urn:x", new byte[] {1, 2, 3}));
    assertThat(a).hasSameHashCodeAs(ArtifactBytes.of("urn:x", new byte[] {1, 2, 3}));
    assertThat(a).isNotEqualTo(ArtifactBytes.of("urn:y", new byte[] {1, 2, 3}));
    assertThat(a).isNotEqualTo(ArtifactBytes.of("urn:x", new byte[] {1, 2}));
    assertThat(a).isNotEqualTo("urn:x");
    assertThat(a.toString()).isEqualTo("ArtifactBytes[id=urn:x, length=3]");
  }
}
