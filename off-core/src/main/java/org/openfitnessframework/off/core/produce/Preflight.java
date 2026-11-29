package org.openfitnessframework.off.core.produce;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.openfitnessframework.off.core.OffCore;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.eval.EvaluationLimits;
import org.openfitnessframework.off.core.eval.Evaluator;
import org.openfitnessframework.off.core.jose.P256PublicKey;
import org.openfitnessframework.off.core.jose.ReportSigner;
import org.openfitnessframework.off.core.jose.Signer;
import org.openfitnessframework.off.core.jose.internal.Base64Url;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.PublicKeyJwk;
import org.openfitnessframework.off.core.model.TrustPolicy;

/**
 * The pre-flight check: a dry run of the real evaluation (OFF 0.3 §10, §11) before a report is
 * published, so a producer gets exactly the evaluator's answer.
 *
 * <p>{@link #check} assembles the request with {@link RequestAssembler} (subject and scope from the
 * first report), authorizes exactly the given trust policy, runs the PROJ-10 {@link Evaluator} with
 * {@link EvaluationLimits#DEFAULTS} and returns its {@link FitnessDecision}. Nothing is signed;
 * unsigned, tampered, untrusted or mismatching reports are excluded exactly as in a real
 * evaluation.
 *
 * <p>The decision has {@code id} {@value #DECISION_ID_PREFIX} followed by the SHA-256 hex of the
 * request's JCS bytes, {@code decidedAt} = {@code evaluatedAt}, and the evaluator identity {@link
 * #EVALUATOR} ({@value #EVALUATOR_ID}, the off-core version). The same inputs give a byte-identical
 * decision.
 *
 * <p>Without the consumer's policy, {@link #selfPolicy} creates a trust policy that trusts the
 * producer's own key. A pre-flight check with such a policy (recognised by its {@code id} prefix
 * {@value #SELF_POLICY_ID_PREFIX}) appends {@link #SELF_POLICY_LIMITATION} after all limitations of
 * the evaluator.
 *
 * <p>Stateless and thread-safe; no network, file system, clock or global mutable state.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10, §11</a>
 */
public final class Preflight {

  /** The prefix of every pre-flight decision {@code id}: {@value}. */
  public static final String DECISION_ID_PREFIX = "urn:off-core:preflight:";

  /** The evaluator {@code id} of every pre-flight decision: {@value}. */
  public static final String EVALUATOR_ID = "urn:off-core:preflight";

  /**
   * The evaluator identity of every pre-flight decision: {@value #EVALUATOR_ID}, off-core version.
   */
  public static final org.openfitnessframework.off.core.model.Evaluator EVALUATOR =
      new org.openfitnessframework.off.core.model.Evaluator(EVALUATOR_ID, OffCoreVersion.VERSION);

  /** The prefix of every self-policy {@code id}: {@value}. */
  public static final String SELF_POLICY_ID_PREFIX = "urn:off-core:self-policy:";

  /** The {@code version} of every self-policy: {@value}. */
  public static final String SELF_POLICY_VERSION = "self";

  /** The limitation line of a pre-flight check with a self-policy: {@value}. */
  public static final String SELF_POLICY_LIMITATION =
      "Pre-flight with a self-generated trust policy; acceptance by a consumer is not established.";

  private Preflight() {}

  /**
   * Runs the pre-flight check.
   *
   * <p>The first report's JWS payload is decoded (without checking the signature) and read with
   * {@link FitnessReportCredential#read(byte[])}, only to take the request's subject and scope from
   * it; trust comes from the evaluation. Reports with another subject or scope are excluded with
   * {@code SUBJECT_MISMATCH} / {@code SCOPE_MISMATCH} as in a real evaluation.
   *
   * <p>Instead of a decision, the violations are returned if the profile or policy is invalid
   * (pointers prefixed {@code /profile}, {@code /trustPolicy}), if the first report's payload
   * cannot be decoded ({@code MALFORMED_JWS}) or read (its codes; pointers prefixed {@code
   * /reports/0}), or if the request cannot be built (pointers into the request, e.g. {@code
   * INVALID_URI} at {@code /id}, {@code INVALID_TIMESTAMP} at {@code /evaluatedAt} for fractional
   * seconds).
   *
   * @param profile the profile bytes and retrieval id
   * @param trustPolicy the trust policy bytes and retrieval id: the consumer's, or a {@link
   *     #selfPolicy}
   * @param reports the signed report JWS bytes and retrieval ids, at least one
   * @param definitions the supported assertion definitions (PROJ-7)
   * @param requestId the {@code id} of the assembled request, an absolute URI
   * @param evaluatedAt the evaluation instant, whole seconds; also the {@code decidedAt}
   * @return the decision, or the violations
   * @throws IllegalArgumentException if {@code reports} is empty (subject and scope come from the
   *     first report)
   */
  public static Validation<FitnessDecision> check(
      ArtifactBytes profile,
      ArtifactBytes trustPolicy,
      List<ArtifactBytes> reports,
      SupportedDefinitions definitions,
      String requestId,
      Instant evaluatedAt) {
    Objects.requireNonNull(reports, "reports");
    Objects.requireNonNull(definitions, "definitions");
    Objects.requireNonNull(requestId, "requestId");
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    if (reports.isEmpty()) {
      throw new IllegalArgumentException(
          "at least one report is required: the request's subject and scope are taken from it");
    }
    RequestAssembler.Inputs inputs = RequestAssembler.read(profile, trustPolicy, reports);
    Validation<FitnessReport> first = firstReport(reports.getFirst().bytes());
    List<Violation> violations = new ArrayList<>(inputs.violations());
    violations.addAll(Json.prefixed("/reports/0", first.violations()));
    if (!violations.isEmpty()) {
      return Validation.invalid(violations);
    }
    TrustPolicy policy = Objects.requireNonNull(inputs.policy());
    Validation<AssembledRequest> assembled =
        RequestAssembler.assemble(
            requestId,
            first.value().subject().toJson(),
            first.value().scope().toJson(),
            evaluatedAt,
            Objects.requireNonNull(inputs.profile()),
            policy,
            profile,
            trustPolicy,
            reports);
    if (!assembled.isValid()) {
      return Validation.invalid(assembled.violations());
    }
    AssembledRequest request = assembled.value();
    Evaluator evaluator =
        Evaluator.create(
            request.resolver(),
            Set.of(request.request().trustPolicy()),
            definitions,
            EvaluationLimits.DEFAULTS,
            EVALUATOR);
    FitnessDecision decision =
        evaluator.evaluate(
            request.ref(), DECISION_ID_PREFIX + request.ref().digest().value(), evaluatedAt);
    if (policy.id().startsWith(SELF_POLICY_ID_PREFIX)) {
      decision = withLimitation(decision, SELF_POLICY_LIMITATION);
    }
    return Validation.valid(decision);
  }

  /**
   * Creates a trust policy that trusts the signer's own key, for a pre-flight check without the
   * consumer's policy.
   *
   * <p>The policy has {@code id} {@value #SELF_POLICY_ID_PREFIX} followed by the SHA-256 hex of the
   * JCS bytes of the signer's public key JWK, {@code version} {@value #SELF_POLICY_VERSION}, and
   * one trusted issuer with the signer's public key (ES256) under {@code kid} and exactly the given
   * definitions as {@code allowedDefinitions}. It is read with PROJ-15; an invalid {@code issuer}
   * or {@code kid} gives the violations ({@code HTTPS_REQUIRED}, {@code INVALID_URI}, …) with
   * pointers into the policy. Its JCS bytes ({@code Jcs.write(policy)}) are the policy input of
   * {@link #check}.
   *
   * @param issuer the issuer of the reports, an HTTPS URI
   * @param signer the signer whose public key is trusted
   * @param kid the key ID used when signing, an HTTPS URI
   * @param definitions the definitions of the records to check, at least one, in this order
   * @return the policy or the violations
   * @throws IllegalArgumentException if {@code definitions} is empty
   * @throws IllegalStateException if the signer's public key is not a P-256 key
   */
  public static Validation<TrustPolicy> selfPolicy(
      String issuer, Signer signer, String kid, List<ArtifactRef> definitions) {
    Objects.requireNonNull(issuer, "issuer");
    Objects.requireNonNull(signer, "signer");
    Objects.requireNonNull(kid, "kid");
    if (Objects.requireNonNull(definitions, "definitions").isEmpty()) {
      throw new IllegalArgumentException(
          "at least one definition is required: a trust policy needs non-empty allowedDefinitions");
    }
    PublicKeyJwk jwk;
    try {
      jwk =
          P256PublicKey.of(Objects.requireNonNull(signer.publicKey(), "signer.publicKey()"))
              .toJwk();
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException("the signer's public key is not a P-256 key", e);
    }
    String id = SELF_POLICY_ID_PREFIX + Digests.sha256(Jcs.write(jwk).value()).value();
    List<JsonValue> allowed = new ArrayList<>(definitions.size());
    for (ArtifactRef definition : definitions) {
      allowed.add(Objects.requireNonNull(definition, "definitions element").toJson());
    }
    JsonValue key =
        Json.object(
            "id",
            new JsonString(kid),
            "algorithm",
            new JsonString(ReportSigner.ALG),
            "key",
            jwk.toJson());
    JsonValue trustedIssuer =
        Json.object(
            "issuer",
            new JsonString(issuer),
            "keys",
            new JsonArray(List.of(key)),
            "allowedDefinitions",
            new JsonArray(allowed));
    return TrustPolicy.read(
        Json.object(
            "specVersion",
            new JsonString(OffCore.SPEC_VERSION),
            "type",
            new JsonString("TrustPolicy"),
            "id",
            new JsonString(id),
            "version",
            new JsonString(SELF_POLICY_VERSION),
            "trustedIssuers",
            new JsonArray(List.of(trustedIssuer))));
  }

  /** Decodes the payload of a JWS (compact form only) and reads the report body. */
  private static Validation<FitnessReport> firstReport(byte[] jws) {
    int first = indexOf(jws, 0);
    int second = first < 0 ? -1 : indexOf(jws, first + 1);
    byte[] payload =
        second < 0 || indexOf(jws, second + 1) >= 0
            ? null
            : Base64Url.decode(jws, first + 1, second);
    if (payload == null || payload.length == 0) {
      return Validation.invalid(
          new Violation(
              ViolationCode.MALFORMED_JWS,
              "",
              "the report is not a JWS Compact Serialization with a base64url payload"));
    }
    return FitnessReportCredential.read(payload).map(FitnessReportCredential::offReport);
  }

  private static int indexOf(byte[] bytes, int from) {
    for (int i = from; i < bytes.length; i++) {
      if (bytes[i] == '.') {
        return i;
      }
    }
    return -1;
  }

  private static FitnessDecision withLimitation(FitnessDecision decision, String line) {
    List<String> limitations = new ArrayList<>(decision.limitations());
    limitations.add(line);
    return new FitnessDecision(
        decision.id(),
        decision.request(),
        decision.evaluator(),
        decision.decidedAt(),
        decision.evaluationStatus(),
        decision.result(),
        decision.requirementResults(),
        decision.errors(),
        limitations);
  }
}
