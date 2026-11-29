package org.openfitnessframework.off.core.produce;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.Scope;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;
import org.openfitnessframework.off.core.value.Timestamps;

/**
 * Assembles an evaluation request from the artifacts a caller holds (OFF 0.3 §9).
 *
 * <p>{@code profile}, {@code trustPolicy} and every entry of {@code reportResources} are {@link
 * ArtifactRef}s with the given retrieval {@code id} and the SHA-256 of the given bytes; {@code
 * reportResources} keeps the given order, duplicates included. {@code purpose} is the profile's
 * {@code purpose.id}; {@code requiredExtensions} is the profile's declarations followed by the
 * policy's further ones, and absent when both are empty.
 *
 * <p>Profile and policy bytes are read with PROJ-15 ({@link FitnessProfile#read(byte[])}, {@link
 * TrustPolicy#read(byte[])}); their violations are returned with the pointer prefixed by the
 * artifact's role ({@code /profile}, {@code /trustPolicy}). Report bytes are not inspected; the
 * evaluation does that. Then the request is read with {@link EvaluationRequest#read}, so invalid
 * ids, subject or times are violations with pointers into the request ({@code INVALID_URI}, {@code
 * HTTPS_REQUIRED}, {@code INVALID_TIMESTAMP}, …). Stateless and thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §9</a>
 */
public final class RequestAssembler {

  private RequestAssembler() {}

  /**
   * Assembles a request and an in-memory resolver.
   *
   * @param requestId the request {@code id}, an absolute URI; also its retrieval id in the resolver
   * @param subject the snapshot to evaluate
   * @param scope the scope
   * @param evaluatedAt the evaluation instant
   * @param profile the profile bytes and retrieval id
   * @param trustPolicy the trust policy bytes and retrieval id
   * @param reports the signed report JWS bytes and retrieval ids, in this order
   * @return the assembled request, or all violations
   */
  public static Validation<AssembledRequest> assemble(
      String requestId,
      AssetBinding subject,
      Scope scope,
      Instant evaluatedAt,
      ArtifactBytes profile,
      ArtifactBytes trustPolicy,
      List<ArtifactBytes> reports) {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(scope, "scope");
    Inputs inputs = read(profile, trustPolicy, reports);
    if (!inputs.violations().isEmpty()) {
      return Validation.invalid(inputs.violations());
    }
    return assemble(
        requestId,
        subject.toJson(),
        scope.toJson(),
        evaluatedAt,
        Objects.requireNonNull(inputs.profile()),
        Objects.requireNonNull(inputs.policy()),
        profile,
        trustPolicy,
        reports);
  }

  /** The PROJ-15 models of profile and policy, or their prefixed violations. */
  record Inputs(
      @Nullable FitnessProfile profile, @Nullable TrustPolicy policy, List<Violation> violations) {}

  static Inputs read(
      ArtifactBytes profile, ArtifactBytes trustPolicy, List<ArtifactBytes> reports) {
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(trustPolicy, "trustPolicy");
    for (ArtifactBytes report : Objects.requireNonNull(reports, "reports")) {
      Objects.requireNonNull(report, "reports element");
    }
    Validation<FitnessProfile> p = FitnessProfile.read(profile.bytes());
    Validation<TrustPolicy> t = TrustPolicy.read(trustPolicy.bytes());
    List<Violation> violations = new ArrayList<>(Json.prefixed("/profile", p.violations()));
    violations.addAll(Json.prefixed("/trustPolicy", t.violations()));
    return new Inputs(
        p.isValid() ? p.value() : null, t.isValid() ? t.value() : null, List.copyOf(violations));
  }

  static Validation<AssembledRequest> assemble(
      String requestId,
      JsonValue subject,
      JsonValue scope,
      Instant evaluatedAt,
      FitnessProfile profileModel,
      TrustPolicy policyModel,
      ArtifactBytes profile,
      ArtifactBytes trustPolicy,
      List<ArtifactBytes> reports) {
    Objects.requireNonNull(requestId, "requestId");
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    List<JsonValue> resources = new ArrayList<>(reports.size());
    for (ArtifactBytes report : reports) {
      resources.add(Json.ref(report.id(), report.digest()));
    }
    Set<String> extensions = new LinkedHashSet<>();
    extensions.addAll(Objects.requireNonNullElse(profileModel.requiredExtensions(), List.of()));
    extensions.addAll(Objects.requireNonNullElse(policyModel.requiredExtensions(), List.of()));
    List<JsonValue> extensionValues = new ArrayList<>();
    for (String extension : extensions) {
      extensionValues.add(new JsonString(extension));
    }
    Validation<EvaluationRequest> request =
        EvaluationRequest.read(
            Json.object(
                "specVersion",
                new JsonString(org.openfitnessframework.off.core.OffCore.SPEC_VERSION),
                "type",
                new JsonString("EvaluationRequest"),
                "id",
                new JsonString(requestId),
                "subject",
                subject,
                "scope",
                scope,
                "purpose",
                new JsonString(profileModel.purpose().id()),
                "profile",
                Json.ref(profile.id(), profile.digest()),
                "trustPolicy",
                Json.ref(trustPolicy.id(), trustPolicy.digest()),
                "evaluatedAt",
                new JsonString(time(evaluatedAt)),
                "reportResources",
                new JsonArray(resources),
                "requiredExtensions",
                extensionValues.isEmpty() ? null : new JsonArray(extensionValues)));
    if (!request.isValid()) {
      return Validation.invalid(request.violations());
    }
    byte[] requestBytes = jcs(request.value());
    InMemoryResolver.Builder resolver =
        InMemoryResolver.builder()
            .add(profile.id(), profile.bytes())
            .add(trustPolicy.id(), trustPolicy.bytes());
    for (ArtifactBytes report : reports) {
      resolver.add(report.id(), report.bytes());
    }
    resolver.add(requestId, requestBytes);
    return Validation.valid(
        new AssembledRequest(
            request.value(),
            new ArtifactRef(requestId, Digests.sha256(requestBytes)),
            resolver.build()));
  }

  /** The JCS bytes of a valid request; a valid model always has them. */
  private static byte[] jcs(EvaluationRequest request) {
    return Jcs.write(request).value();
  }

  /**
   * The §4.2 form, or the ISO form for an instant that is not a timestamp (reported by reading).
   */
  private static String time(Instant instant) {
    try {
      return Timestamps.format(instant);
    } catch (IllegalArgumentException e) {
      return instant.toString();
    }
  }
}
