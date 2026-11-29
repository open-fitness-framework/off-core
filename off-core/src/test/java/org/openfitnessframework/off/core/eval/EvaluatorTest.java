package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;

/** The façade (AC-1 – AC-6). */
class EvaluatorTest {

  private static Case withReport() {
    Case c = decisionCase();
    c.report("https://validator.example/reports/a.jwt", sign(report()));
    return c;
  }

  @Test
  @DisplayName("§10 AC-1: create rejects null arguments and an empty set of authorized policies")
  @SuppressWarnings("NullAway")
  void createChecksArguments() {
    Case c = decisionCase();
    InMemoryResolver resolver = c.resolver();
    Set<ArtifactRef> policies = Set.of(c.policyRef());
    assertThatThrownBy(
            () -> Evaluator.create(resolver, Set.of(), c.definitions, c.limits, IDENTITY))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Evaluator.create(null, policies, c.definitions, c.limits, IDENTITY))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> Evaluator.create(resolver, null, c.definitions, c.limits, IDENTITY))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> Evaluator.create(resolver, policies, null, c.limits, IDENTITY))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> Evaluator.create(resolver, policies, c.definitions, null, IDENTITY))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> Evaluator.create(resolver, policies, c.definitions, c.limits, null))
        .isInstanceOf(NullPointerException.class);
    assertThat(Evaluator.create(resolver, policies, c.definitions, c.limits, IDENTITY).identity())
        .isEqualTo(IDENTITY);
  }

  @Test
  @DisplayName("§10 AC-1: the authorized set is copied; later changes have no effect")
  void authorizedSetIsCopied() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    List<ArtifactRef> policies = new ArrayList<>(List.of(c.policyRef()));
    Evaluator evaluator =
        Evaluator.create(c.resolver(), policies, c.definitions, c.limits, IDENTITY);
    policies.clear();
    FitnessDecision decision =
        evaluator.evaluate(pin(REQUEST_ID, request), DECISION_ID, DECIDED_AT);
    assertThat(decision.result()).isEqualTo(DecisionResult.FIT);
  }

  @Test
  @DisplayName(
      "§11 AC-1 / AC-2: one evaluator runs many evaluations, also concurrently, with equal results")
  void reusableAndThreadSafe() throws Exception {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    Evaluator evaluator = evaluator(c);
    ArtifactRef ref = pin(REQUEST_ID, request);
    FitnessDecision first = evaluator.evaluate(ref, DECISION_ID, DECIDED_AT);
    ExecutorService pool = Executors.newFixedThreadPool(4);
    try {
      List<Future<FitnessDecision>> futures = new ArrayList<>();
      for (int i = 0; i < 16; i++) {
        futures.add(pool.submit(() -> evaluator.evaluate(ref, DECISION_ID, DECIDED_AT)));
      }
      for (Future<FitnessDecision> f : futures) {
        assertThat(f.get()).isEqualTo(first);
      }
    } finally {
      pool.shutdown();
    }
  }

  @Test
  @DisplayName("§11 AC-2: the decision carries the caller's request, id, decidedAt and identity")
  void headerMembers() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    ArtifactRef ref = pin(REQUEST_ID, request);
    Instant decidedAt = Instant.parse("2026-12-01T00:00:00Z");
    FitnessDecision decision =
        evaluator(c).evaluate(ref, "urn:uuid:9b2c1f7e-0d1c-4c1e-9a55-2f9a3d0e7b11", decidedAt);
    assertThat(decision.request()).isEqualTo(ref);
    assertThat(decision.id()).isEqualTo("urn:uuid:9b2c1f7e-0d1c-4c1e-9a55-2f9a3d0e7b11");
    assertThat(decision.decidedAt()).isEqualTo(decidedAt);
    assertThat(decision.evaluator()).isEqualTo(IDENTITY);
    assertThat(text(decision)).contains("\"specVersion\":\"0.3-draft\"");
    assertThat(decision.evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(decision.errors()).isEmpty();
  }

  @Test
  @DisplayName("§10.1 / §11 AC-3: a request that is not found → error decision INVALID_REQUEST")
  void requestNotFound() {
    Case c = withReport();
    ArtifactRef ref = pin(REQUEST_ID, c.requestBytes());
    FitnessDecision decision = evaluator(c).evaluate(ref, DECISION_ID, DECIDED_AT);
    assertError(decision, "INVALID_REQUEST");
    assertThat(decision.errors().getFirst().message()).contains("NOT_FOUND");
  }

  @Test
  @DisplayName(
      "§4.3 / §10.1 / §11 AC-3: a request with DIGEST_MISMATCH → error decision INVALID_REQUEST")
  void requestDigestMismatch() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    ArtifactResolver delegate = c.resolver();
    byte[] other = Arrays.copyOf(request, request.length + 1);
    other[request.length] = ' ';
    ArtifactResolver resolver =
        r ->
            r.id().equals(REQUEST_ID)
                ? ArtifactResolver.Lookup.found(new ByteArrayInputStream(other))
                : delegate.lookup(r);
    FitnessDecision decision =
        Evaluator.create(resolver, Set.of(c.policyRef()), c.definitions, c.limits, IDENTITY)
            .evaluate(pin(REQUEST_ID, request), DECISION_ID, DECIDED_AT);
    assertError(decision, "INVALID_REQUEST");
    assertThat(decision.errors().getFirst().message()).contains("DIGEST_MISMATCH");
  }

  @Test
  @DisplayName(
      "§10.1 / §11 AC-3: a request over the artifact limit → error decision RESOURCE_LIMIT")
  void requestOverLimit() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    c.limits = EvaluationLimits.DEFAULTS.withMaxArtifactBytes(request.length - 1);
    FitnessDecision decision =
        evaluator(c).evaluate(pin(REQUEST_ID, request), DECISION_ID, DECIDED_AT);
    assertError(decision, "RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§10.1 / §11 AC-3: request bytes that are no valid request → INVALID_REQUEST")
  void requestInvalid() {
    Case c = withReport();
    byte[] request = "{\"type\":\"EvaluationRequest\"}".getBytes(StandardCharsets.UTF_8);
    c.add(REQUEST_ID, request);
    FitnessDecision decision =
        evaluator(c).evaluate(pin(REQUEST_ID, request), DECISION_ID, DECIDED_AT);
    assertThat(decision.evaluationStatus()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(decision.result()).isNull();
    assertThat(decision.errors())
        .isNotEmpty()
        .allSatisfy(e -> assertThat(e.code()).isEqualTo("INVALID_REQUEST"));
  }

  @Test
  @DisplayName(
      "§10.1 / §11 AC-3: request bytes over the document limit → error decision RESOURCE_LIMIT")
  void requestOverDocumentLimit() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    c.limits =
        EvaluationLimits.DEFAULTS.withDocumentLimits(
            org.openfitnessframework.off.core.json.JsonLimits.DEFAULTS.withMaxDocumentBytes(100));
    FitnessDecision decision =
        evaluator(c).evaluate(pin(REQUEST_ID, request), DECISION_ID, DECIDED_AT);
    assertError(decision, "RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§11 AC-4: decidedAt before the request's evaluatedAt → IllegalArgumentException")
  void decidedBeforeEvaluated() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    Evaluator evaluator = evaluator(c);
    ArtifactRef ref = pin(REQUEST_ID, request);
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, EVALUATED_AT.minusSeconds(1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("evaluatedAt");
  }

  @Test
  @DisplayName("§11 AC-4 / EC-9: decidedAt equal to evaluatedAt is valid")
  void decidedEqualsEvaluated() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    FitnessDecision decision =
        evaluator(c).evaluate(pin(REQUEST_ID, request), DECISION_ID, EVALUATED_AT);
    assertThat(decision.decidedAt()).isEqualTo(EVALUATED_AT);
    assertThat(decision.result()).isEqualTo(DecisionResult.FIT);
  }

  @Test
  @DisplayName(
      "§11 AC-4: null arguments → NullPointerException; a decisionId that is not an absolute"
          + " URI or a fractional decidedAt → IllegalArgumentException")
  @SuppressWarnings("NullAway")
  void callerErrors() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    Evaluator evaluator = evaluator(c);
    ArtifactRef ref = pin(REQUEST_ID, request);
    assertThatThrownBy(() -> evaluator.evaluate(null, DECISION_ID, DECIDED_AT))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> evaluator.evaluate(ref, null, DECIDED_AT))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> evaluator.evaluate(ref, "decisions/1", DECIDED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, DECIDED_AT.plusMillis(1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§11 AC-4: an unreadable request with an early decidedAt is an error decision")
  void unreadableRequestNoTimeCheck() {
    Case c = withReport();
    byte[] request = "[]".getBytes(StandardCharsets.UTF_8);
    c.add(REQUEST_ID, request);
    FitnessDecision decision =
        evaluator(c)
            .evaluate(pin(REQUEST_ID, request), DECISION_ID, Instant.parse("2000-01-01T00:00:00Z"));
    assertError(decision, "INVALID_REQUEST");
  }

  @Test
  @DisplayName("§11 AC-5: the decision's JCS bytes read back to an equal decision")
  void jcsRoundTrip() {
    Case c = withReport();
    c.report("https://untrusted.example/r.jwt", sign(jcs(report()), KID, 2));
    FitnessDecision decision = decide(c);
    byte[] bytes = Jcs.write(decision).value();
    assertThat(FitnessDecision.read(bytes).value()).isEqualTo(decision);
    assertThat(Jcs.write(FitnessDecision.read(bytes).value()).value()).isEqualTo(bytes);
  }

  @Test
  @DisplayName(
      "§10.1 / §11 AC-6: PROJ-9 errors are copied unchanged into an error decision with the two"
          + " standard limitations")
  void preparationErrors() {
    Case c = withReport();
    c.resolveProfile = false;
    c.resolvePolicy = false;
    List<org.openfitnessframework.off.core.model.DecisionError> expected = c.errors();
    FitnessDecision decision = decide(c);
    assertThat(decision.evaluationStatus()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(decision.result()).isNull();
    assertThat(decision.errors()).isEqualTo(expected).hasSize(2);
    assertThat(decision.requirementResults()).isEmpty();
    assertThat(decision.limitations()).containsExactly(SUBMITTED_ONLY, NO_REVOCATION);
    assertThat(FitnessDecision.read(bytes(decision)).value()).isEqualTo(decision);
  }

  private static void assertError(FitnessDecision decision, String code) {
    assertThat(decision.evaluationStatus()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(decision.result()).isNull();
    assertThat(decision.requirementResults()).isEmpty();
    assertThat(codes(decision.errors())).isEqualTo(code);
    assertThat(decision.limitations()).containsExactly(SUBMITTED_ONLY, NO_REVOCATION);
  }
}
