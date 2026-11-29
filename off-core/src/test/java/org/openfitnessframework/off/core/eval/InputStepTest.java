package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;

/** Step 1: validate and resolve inputs (§10.1, AC-1 – AC-11). */
class InputStepTest {

  /** A resolver that records every lookup. */
  static final class Recording implements ArtifactResolver {
    final ArtifactResolver delegate;
    final List<String> ids = Collections.synchronizedList(new ArrayList<>());

    Recording(ArtifactResolver delegate) {
      this.delegate = delegate;
    }

    @Override
    public Lookup lookup(ArtifactRef ref) {
      ids.add(ref.id());
      return delegate.lookup(ref);
    }
  }

  private static PreparationResult prepare(Case c, ArtifactResolver resolver) {
    return EvaluationPreparation.prepare(
        c.requestBytes(), resolver, Set.of(c.policyRef()), c.definitions, c.limits);
  }

  private static List<DecisionError> errors(PreparationResult result) {
    assertThat(result).isInstanceOf(EvaluationError.class);
    return ((EvaluationError) result).errors();
  }

  // ---------------------------------------------------------------- AC-1, AC-11

  @Test
  @DisplayName(
      "§10.1 AC-1 / AC-11: valid inputs with empty reportResources give a prepared evaluation")
  void emptyReportResources() {
    PreparationResult result = new Case().prepare();
    assertThat(result.isPrepared()).isTrue();
    PreparedEvaluation prepared = (PreparedEvaluation) result;
    assertThat(prepared.inventory()).isEmpty();
    assertThat(prepared.request().reportResources()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "null", "[]", "{}", "\"x\"", "{\"type\":\"EvaluationRequest\"}", "{"})
  @DisplayName("§10.1 AC-1: arbitrary request bytes never throw; they give INVALID_REQUEST")
  void garbageNeverThrows(String text) {
    PreparationResult result =
        EvaluationPreparation.prepare(
            text.getBytes(StandardCharsets.UTF_8),
            new Case().resolver(),
            Set.of(new Case().policyRef()),
            noDefinitions(),
            EvaluationLimits.DEFAULTS);
    assertThat(result.isPrepared()).isFalse();
    assertThat(errors(result)).isNotEmpty().allMatch(e -> e.code().equals("INVALID_REQUEST"));
  }

  @Test
  @DisplayName("§10.1 AC-1: the request can be passed as model; same result as the bytes")
  void requestModel() {
    Case c = new Case();
    EvaluationRequest model = EvaluationRequest.read(c.requestBytes()).value();
    PreparationResult result =
        EvaluationPreparation.prepare(
            model, c.resolver(), List.of(c.policyRef()), c.definitions, c.limits);
    assertThat(result).isEqualTo(c.prepare());
  }

  @Test
  @DisplayName("§10.1 AC-1: an empty set of authorized policies is a programming error")
  void emptyAuthorizedSet() {
    Case c = new Case();
    assertThatThrownBy(() ->
            EvaluationPreparation.prepare(
                c.requestBytes(), c.resolver(), Set.of(), c.definitions, c.limits))
        .isInstanceOf(IllegalArgumentException.class);
    EvaluationRequest model = EvaluationRequest.read(c.requestBytes()).value();
    assertThatThrownBy(() ->
            EvaluationPreparation.prepare(model, c.resolver(), List.of(), c.definitions, c.limits))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---------------------------------------------------------------- AC-3

  @Test
  @DisplayName(
      "§10.1 AC-3: request bytes over the document limit → RESOURCE_LIMIT, nothing resolved")
  void requestTooLarge() {
    Case c = new Case();
    int size = c.requestBytes().length;
    c.limits =
        EvaluationLimits.DEFAULTS.withDocumentLimits(
            JsonLimits.DEFAULTS.withMaxDocumentBytes(size - 1));
    Recording resolver = new Recording(c.resolver());
    List<DecisionError> errors = errors(prepare(c, resolver));
    assertThat(codes(errors)).isEqualTo("RESOURCE_LIMIT");
    assertThat(errors.getFirst().message()).contains("request");
    assertThat(resolver.ids).isEmpty();

    c.limits =
        EvaluationLimits.DEFAULTS.withDocumentLimits(
            JsonLimits.DEFAULTS.withMaxDocumentBytes(size));
    PreparationResult exact = prepare(c, c.resolver());
    if (exact instanceof EvaluationError e) {
      assertThat(e.errors()).noneMatch(x -> x.message().startsWith("request"));
    }
  }

  @Test
  @DisplayName("§10.1 AC-3: a reader limit of the request (depth) → RESOURCE_LIMIT")
  void requestReaderLimit() {
    Case c = new Case();
    c.limits = EvaluationLimits.DEFAULTS.withDocumentLimits(JsonLimits.DEFAULTS.withMaxDepth(2));
    assertThat(codes(errors(prepare(c, c.resolver())))).isEqualTo("RESOURCE_LIMIT");
  }

  @Test
  @DisplayName(
      "§10.1 AC-3 / EC-7: 10,000 reportResources are processed, 10,001 → RESOURCE_LIMIT and nothing"
          + " is resolved")
  void tooManyReports() {
    ArtifactRef missing = pin("https://validator.example/reports/missing.jwt", new byte[] {1});
    Case c = new Case();
    for (int i = 0; i < 10_000; i++) {
      c.reference(missing);
    }
    PreparedEvaluation prepared = c.prepared();
    assertThat(prepared.inventory()).hasSize(10_000);
    assertThat(reasons(prepared.inventory().getFirst())).containsExactly("REPORT_UNAVAILABLE");
    assertThat(prepared.inventory().get(9_999)).isInstanceOf(InventoryEntry.Duplicate.class);

    c.reference(missing);
    Recording resolver = new Recording(c.resolver());
    List<DecisionError> errors = errors(prepare(c, resolver));
    assertThat(codes(errors)).isEqualTo("RESOURCE_LIMIT");
    assertThat(errors.getFirst().message()).contains("/reportResources");
    assertThat(resolver.ids).isEmpty();
  }

  @Test
  @DisplayName("§10.1 AC-2 / AC-3: the report count limit comes from EvaluationLimits")
  void reportLimitFromLimits() {
    Case c = new Case();
    c.reference(pin("https://validator.example/reports/a.jwt", new byte[] {1}));
    c.reference(pin("https://validator.example/reports/b.jwt", new byte[] {2}));
    c.limits = EvaluationLimits.DEFAULTS.withMaxReportResources(1);
    assertThat(codes(c.errors())).isEqualTo("RESOURCE_LIMIT");
    c.limits = EvaluationLimits.DEFAULTS.withMaxReportResources(2);
    assertThat(c.prepared().inventory()).hasSize(2);
  }

  // ---------------------------------------------------------------- AC-4

  @Test
  @DisplayName(
      "§10.1 / §9 AC-4: an invalid request → INVALID_REQUEST, profile and policy not resolved")
  void invalidRequest() {
    Case c = new Case().request(r -> with(r, "/id", "5"));
    Recording resolver = new Recording(c.resolver());
    List<DecisionError> errors = errors(prepare(c, resolver));
    assertThat(codes(errors)).isEqualTo("INVALID_REQUEST");
    assertThat(errors.getFirst().message()).contains("WRONG_JSON_TYPE").contains("\"/id\"");
    assertThat(resolver.ids).isEmpty();
  }

  @Test
  @DisplayName(
      "§10.1 / §2.2 AC-4: a request declaring extensions → UNSUPPORTED_EXTENSION, nothing resolved")
  void requestExtension() {
    Case c = new Case().request(r -> with(r, "/requiredExtensions", "[\"" + Extensions.E5 + "\"]"));
    Recording resolver = new Recording(c.resolver());
    List<DecisionError> errors = errors(prepare(c, resolver));
    assertThat(codes(errors)).isEqualTo("UNSUPPORTED_EXTENSION");
    assertThat(errors.getFirst().message()).contains("/requiredExtensions/0");
    assertThat(resolver.ids).isEmpty();
  }

  @Test
  @DisplayName("§10.1 AC-4 / AC-10: invalid request and declared extension → both errors")
  void requestInvalidAndExtension() {
    Case c =
        new Case()
            .request(
                r -> with(without(r, "/id"), "/requiredExtensions", "[\"" + Extensions.E5 + "\"]"));
    assertThat(codes(c.errors())).isEqualTo("INVALID_REQUEST,UNSUPPORTED_EXTENSION");
  }

  // ---------------------------------------------------------------- AC-5, AC-6

  @Test
  @DisplayName(
      "§10.1 AC-5: a trustPolicy that is not authorized → POLICY_UNAVAILABLE, the policy is not"
          + " resolved")
  void policyNotAuthorized() {
    Case c = new Case();
    Recording resolver = new Recording(c.resolver());
    ArtifactRef other = pin(POLICY_ID, new byte[] {1});
    PreparationResult result =
        EvaluationPreparation.prepare(
            c.requestBytes(), resolver, Set.of(other), c.definitions, c.limits);
    List<DecisionError> errors = errors(result);
    assertThat(codes(errors)).isEqualTo("POLICY_UNAVAILABLE");
    assertThat(errors.getFirst().message()).contains("\"/trustPolicy\"");
    assertThat(resolver.ids).containsExactly(PROFILE_ID);
  }

  @Test
  @DisplayName("§10.1 AC-5: authorization needs the exact id and digest")
  void policyAuthorizationExact() {
    Case c = new Case();
    ArtifactRef sameDigestOtherId =
        new ArtifactRef("https://city.example/policies/other", c.policyRef().digest());
    c.authorized = Set.of(sameDigestOtherId);
    assertThat(codes(c.errors())).isEqualTo("POLICY_UNAVAILABLE");
    ArtifactRef sameIdOtherDigest = pin(POLICY_ID, new byte[] {7});
    c.authorized = Set.of(sameIdOtherDigest, sameDigestOtherId);
    assertThat(codes(c.errors())).isEqualTo("POLICY_UNAVAILABLE");
    c.authorized = Set.of(sameIdOtherDigest, c.policyRef());
    assertThat(c.prepare().isPrepared()).isTrue();
  }

  @Test
  @DisplayName("§10.1 AC-6: an authorized policy that is not found → POLICY_UNAVAILABLE")
  void policyNotFound() {
    Case c = new Case();
    c.resolvePolicy = false;
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("POLICY_UNAVAILABLE");
    assertThat(errors.getFirst().message()).contains("NOT_FOUND");
  }

  @Test
  @DisplayName(
      "§10.1 / §4.3 AC-6 / EC-2: the resolver returns other bytes → POLICY_UNAVAILABLE (digest"
          + " mismatch), never the other bytes")
  void policyDigestMismatch() {
    Case c = new Case();
    ArtifactResolver delegate = c.resolver();
    ArtifactResolver resolver =
        ref ->
            ref.id().equals(POLICY_ID)
                ? ArtifactResolver.Lookup.found(new ByteArrayInputStream(c.profileBytes))
                : delegate.lookup(ref);
    List<DecisionError> errors = errors(prepare(c, resolver));
    assertThat(codes(errors)).isEqualTo("POLICY_UNAVAILABLE");
    assertThat(errors.getFirst().message()).contains("DIGEST_MISMATCH");
  }

  @Test
  @DisplayName("§10.1 AC-6: an authorized policy over the artifact limit → POLICY_UNAVAILABLE")
  void policyTooLarge() {
    Case c = new Case();
    c.policy(with(EvalFixtures.policy(), "/version", "\"" + "v".repeat(5_000) + "\""));
    assertThat(c.policyBytes.length).isGreaterThan(c.profileBytes.length);
    c.limits = EvaluationLimits.DEFAULTS.withMaxArtifactBytes(c.policyBytes.length - 1);
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("POLICY_UNAVAILABLE");
    assertThat(errors.getFirst().message()).contains("RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§10.1 / §8.2 AC-6: an invalid policy → POLICY_UNAVAILABLE naming code and pointer")
  void policyInvalid() {
    Case c = new Case().policy(with(EvalFixtures.policy(), "/version", "5"));
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("POLICY_UNAVAILABLE");
    assertThat(errors.getFirst().message())
        .contains("trust policy " + POLICY_ID)
        .contains("WRONG_JSON_TYPE")
        .contains("\"/version\"");
  }

  @Test
  @DisplayName("§10.1 / §2.2 AC-6: a policy declaring extensions → UNSUPPORTED_EXTENSION")
  void policyExtension() {
    Case c =
        new Case()
            .policy(
                with(EvalFixtures.policy(), "/requiredExtensions", "[\"" + Extensions.E4 + "\"]"));
    assertThat(codes(c.errors())).isEqualTo("UNSUPPORTED_EXTENSION");
  }

  // ---------------------------------------------------------------- AC-7

  @Test
  @DisplayName("§10.1 AC-7: a profile that is not found → INVALID_PROFILE")
  void profileNotFound() {
    Case c = new Case();
    c.resolveProfile = false;
    assertThat(codes(c.errors())).isEqualTo("INVALID_PROFILE");
  }

  @Test
  @DisplayName("§10.1 / §4.3 AC-7: a profile with a digest mismatch → INVALID_PROFILE")
  void profileDigestMismatch() {
    Case c = new Case();
    ArtifactResolver delegate = c.resolver();
    ArtifactResolver resolver =
        ref ->
            ref.id().equals(PROFILE_ID)
                ? ArtifactResolver.Lookup.found(new ByteArrayInputStream(c.policyBytes))
                : delegate.lookup(ref);
    List<DecisionError> errors = errors(prepare(c, resolver));
    assertThat(codes(errors)).isEqualTo("INVALID_PROFILE");
    assertThat(errors.getFirst().message()).contains("DIGEST_MISMATCH");
  }

  @Test
  @DisplayName("§10.1 / §5.1 AC-7: an invalid profile → INVALID_PROFILE")
  void profileInvalid() {
    Case c = new Case().profile(with(EvalFixtures.profile(), "/name", "5"));
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("INVALID_PROFILE");
    assertThat(errors.getFirst().message()).contains("profile " + PROFILE_ID).contains("\"/name\"");
  }

  @Test
  @DisplayName("§10.1 AC-7: a profile over the artifact limit → RESOURCE_LIMIT")
  void profileTooLarge() {
    Case c = new Case();
    c.profile(with(EvalFixtures.profile(), "/name", "\"" + "n".repeat(5_000) + "\""));
    c.limits = EvaluationLimits.DEFAULTS.withMaxArtifactBytes(c.profileBytes.length - 1);
    assertThat(c.policyBytes.length).isLessThan(c.profileBytes.length);
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("RESOURCE_LIMIT");
    assertThat(errors.getFirst().message()).contains("profile");
  }

  @Test
  @DisplayName("§10.1 AC-7: a reader limit of the profile → RESOURCE_LIMIT")
  void profileReaderLimit() {
    Case c = new Case();
    c.profile(with(EvalFixtures.profile(), "/name", "\"" + "n".repeat(5_000) + "\""));
    c.limits =
        EvaluationLimits.DEFAULTS.withDocumentLimits(JsonLimits.DEFAULTS.withMaxStringBytes(4_000));
    assertThat(codes(c.errors())).isEqualTo("RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§10.1 / §2.2 AC-7: a profile declaring extensions → UNSUPPORTED_EXTENSION")
  void profileExtension() {
    Case c =
        new Case()
            .profile(
                with(EvalFixtures.profile(), "/requiredExtensions", "[\"" + Extensions.E3 + "\"]"));
    assertThat(codes(c.errors())).isEqualTo("UNSUPPORTED_EXTENSION");
  }

  @Test
  @DisplayName(
      "§10.1 / §5.2 / §7.1 AC-7: a requirement contradicting a supported definition →"
          + " INVALID_PROFILE with the PROJ-7 code")
  void profileContradictsDefinition() {
    JsonObject definition =
        (JsonObject)
            json(
                "{\"specVersion\":\"0.3-draft\",\"type\":\"AssertionDefinition\","
                    + "\"id\":\"https://defs.example.org/off/schema-conformity/9\","
                    + "\"version\":\"9\",\"kind\":\"test\",\"name\":\"Schema conformity\","
                    + "\"assessedProperty\":\"Conforms.\","
                    + "\"parameterSchema\":{\"type\":\"object\",\"required\":[\"other\"]},"
                    + "\"interpretation\":\"Passed if valid.\",\"indeterminateCases\":[]}");
    byte[] bytes = jcs(definition);
    ArtifactRef ref =
        new ArtifactRef("https://defs.example.org/off/schema-conformity/9", Digests.sha256(bytes));
    Validation<SupportedDefinitions> set =
        SupportedDefinitions.build(List.of(DefinitionEntry.genericOnly(ref, bytes)));
    Case c =
        new Case()
            .profile(
                with(EvalFixtures.profile(), "/requirements/0/statement/definition", ref.toJson()));
    c.definitions = set.value();
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("INVALID_PROFILE");
    assertThat(errors.getFirst().message())
        .contains("SCHEMA_VIOLATION")
        .contains("/requirements/0/statement/parameters");
  }

  @Test
  @DisplayName(
      "§10.1 EC-1: profile and trustPolicy pinning the same policy bytes → INVALID_PROFILE only")
  void profilePinsPolicy() {
    Case c = new Case();
    c.profileBytes = c.policyBytes;
    List<DecisionError> errors = c.errors();
    assertThat(errors).isNotEmpty().allMatch(e -> e.code().equals("INVALID_PROFILE"));
  }

  // ---------------------------------------------------------------- AC-8, AC-9, AC-10

  @Test
  @DisplayName("§10.1 / §9 AC-8: purpose differing from the profile's purpose.id → INVALID_REQUEST")
  void purposeMismatch() {
    Case c = new Case().request(r -> with(r, "/purpose", "\"https://purposes.example.org/other\""));
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("INVALID_REQUEST");
    assertThat(errors.getFirst().message()).contains("\"/purpose\"");
  }

  @Test
  @DisplayName(
      "§9 AC-8 / EC-10: requiredExtensions must equal the union of the profile's and the policy's")
  void extensionUnion() {
    assertThat(InputStep.extensionsConsistent(null, null, null)).isTrue();
    assertThat(
            InputStep.extensionsConsistent(
                List.of(Extensions.E2, Extensions.E1),
                List.of(Extensions.E1),
                List.of(Extensions.E2)))
        .isTrue();
    assertThat(InputStep.extensionsConsistent(List.of(Extensions.E1), null, null)).isFalse();
    assertThat(InputStep.extensionsConsistent(null, List.of(Extensions.E1), null)).isFalse();
    assertThat(InputStep.extensionsConsistent(null, null, List.of(Extensions.E4))).isFalse();
    assertThat(
            InputStep.extensionsConsistent(
                List.of(Extensions.E1), List.of(Extensions.E1), List.of(Extensions.E4)))
        .isFalse();
  }

  @Test
  @DisplayName(
      "§10.1 AC-9: ArtifactRef ids of profile and policy that differ from the documents' ids are no"
          + " error")
  void artifactRefIdsMayDiffer() {
    PreparedEvaluation prepared = new Case().prepared();
    assertThat(prepared.request().profile().id()).isEqualTo(PROFILE_ID);
    assertThat(prepared.profile().id()).isNotEqualTo(PROFILE_ID);
    assertThat(prepared.request().trustPolicy().id()).isEqualTo(POLICY_ID);
    assertThat(prepared.policy().id()).isNotEqualTo(POLICY_ID);
  }

  @Test
  @DisplayName(
      "§10.1 AC-10 / EC-3: invalid policy and invalid profile → both errors in the order policy,"
          + " profile; no cross-check")
  void severalErrors() {
    Case c =
        new Case()
            .policy(with(EvalFixtures.policy(), "/version", "5"))
            .profile(with(with(EvalFixtures.profile(), "/name", "5"), "/version", "5"))
            .request(r -> with(r, "/purpose", "\"https://purposes.example.org/other\""));
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("POLICY_UNAVAILABLE,INVALID_PROFILE,INVALID_PROFILE");
    assertThat(errors.get(0).message()).startsWith("trust policy");
    assertThat(errors.get(1).message()).startsWith("profile").contains("\"/name\"");
    assertThat(errors.get(2).message()).startsWith("profile").contains("\"/version\"");
  }

  @Test
  @DisplayName(
      "§10.1 AC-10: an unauthorized policy does not stop the profile check; cross-checks need both")
  void policyAndProfileIndependent() {
    Case c =
        new Case()
            .profile(without(EvalFixtures.profile(), "/name"))
            .request(r -> with(r, "/purpose", "\"https://purposes.example.org/other\""));
    c.authorized = Set.of(pin(POLICY_ID, new byte[] {1}));
    assertThat(codes(c.errors())).isEqualTo("POLICY_UNAVAILABLE,INVALID_PROFILE");
  }

  @Test
  @DisplayName("§10.1 AC-10: cross-check errors come after policy and profile, both valid")
  void crossCheckOnlyWhenBothValid() {
    Case c = new Case().request(r -> with(r, "/purpose", "\"https://purposes.example.org/other\""));
    c.policy(with(EvalFixtures.policy(), "/version", "\"4\""));
    assertThat(codes(c.errors())).isEqualTo("INVALID_REQUEST");
  }

  // ---------------------------------------------------------------- AC-27 in step 1

  @Test
  @DisplayName(
      "§10.1 AC-27: the total byte limit exceeded by profile and policy → only RESOURCE_LIMIT")
  void totalLimitInStepOne() {
    Case c = new Case().profile(without(EvalFixtures.profile(), "/name"));
    c.limits = EvaluationLimits.DEFAULTS.withMaxTotalResolvedBytes(c.policyBytes.length);
    List<DecisionError> errors = c.errors();
    assertThat(codes(errors)).isEqualTo("RESOURCE_LIMIT");
    assertThat(errors.getFirst().message()).contains("total");
  }
}
