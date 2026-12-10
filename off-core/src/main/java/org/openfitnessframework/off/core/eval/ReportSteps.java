package org.openfitnessframework.off.core.eval;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.KeyLookup;
import org.openfitnessframework.off.core.jose.ReportVerifier;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.resolve.Resolution;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;

/**
 * Steps 2–5 of the evaluation (§10.1, §10.2): resolve and authenticate each distinct report, check
 * subject, scope and time, then account for duplicates and equivocation.
 */
final class ReportSteps {

  /** Primary order of §10.1 / AC-21: digest value, then {@code id}, plain {@code String} order. */
  static final Comparator<ArtifactRef> PRIMARY_ORDER =
      Comparator.comparing((ArtifactRef r) -> r.digest().value()).thenComparing(ArtifactRef::id);

  /** PROJ-6 codes of the JWS form, header, algorithm, key and signature (§8.1). */
  private static final Set<ViolationCode> SIGNATURE_CODES =
      Set.of(
          ViolationCode.MALFORMED_JWS,
          ViolationCode.INVALID_HEADER,
          ViolationCode.UNSUPPORTED_ALGORITHM,
          ViolationCode.UNKNOWN_KEY,
          ViolationCode.INVALID_SIGNATURE);

  /** The outcome of steps 2–4 for one distinct {@code ArtifactRef}. */
  private sealed interface Outcome {}

  /** Step 2 failed: exactly one reason, the content is never inspected. */
  private record Failed(ReportReason reason) implements Outcome {}

  /**
   * Steps 2 passed: what is kept of the report (PROJ-18), never the payload or the credential.
   *
   * @param summary the report {@code id} and {@code issuer}
   * @param reasons the reasons of steps 3 and 4, possibly none
   * @param fingerprint the SHA-256 of the payload's JCS form, for step 5
   * @param findings the findings of steps 6 and 7, or {@code null} if they are not collected
   */
  private record Authenticated(
      ReportSummary summary,
      List<ReportReason> reasons,
      String fingerprint,
      RecordSteps.@Nullable Findings findings)
      implements Outcome {}

  /** The exact issuer and report {@code id} of an authenticated report. */
  private record Identity(String issuer, String id) {}

  private static final Comparator<Identity> IDENTITY_ORDER =
      Comparator.comparing(Identity::issuer).thenComparing(Identity::id);

  private ReportSteps() {}

  /**
   * Builds the inventory.
   *
   * @param recordSteps the matching and admission rules if findings are collected (the evaluator),
   *     or {@code null} (preparation only)
   * @param findings receives the findings of every authenticated report if {@code recordSteps} is
   *     given
   * @return one entry per {@code reportResources} entry in request order, or {@code null} if the
   *     byte budget was exceeded
   */
  static @Nullable List<InventoryEntry> inventory(
      EvaluationRequest request,
      KeyLookup lookup,
      VerifiedResolution resolution,
      JsonLimits documentLimits,
      ByteBudget budget,
      @Nullable RecordSteps recordSteps,
      Map<ArtifactRef, RecordSteps.Findings> findings) {
    // steps 2–4, once per distinct ArtifactRef: identical refs pin identical bytes
    Map<ArtifactRef, Outcome> outcomes = new LinkedHashMap<>();
    for (ArtifactRef ref : request.reportResources()) {
      if (outcomes.containsKey(ref)) {
        continue;
      }
      Outcome outcome =
          authenticate(ref, request, lookup, resolution, documentLimits, budget, recordSteps);
      if (budget.isExceeded()) {
        return null;
      }
      if (outcome instanceof Authenticated a && a.findings() != null) {
        findings.put(ref, a.findings());
      }
      outcomes.put(ref, outcome);
    }
    Map<ArtifactRef, InventoryEntry> states = deduplicate(outcomes);

    // listing in request order; later occurrences of the same ref are duplicates of its primary
    List<InventoryEntry> inventory = new ArrayList<>();
    Set<ArtifactRef> seen = new HashSet<>();
    for (ArtifactRef ref : request.reportResources()) {
      InventoryEntry state = Objects.requireNonNull(states.get(ref));
      if (seen.add(ref)) {
        inventory.add(state);
      } else if (state instanceof InventoryEntry.Quarantined q) {
        inventory.add(q);
      } else if (state instanceof InventoryEntry.Duplicate d) {
        inventory.add(new InventoryEntry.Duplicate(ref, d.primary()));
      } else {
        inventory.add(new InventoryEntry.Duplicate(ref, ref));
      }
    }
    return inventory;
  }

  // ---------------------------------------------------------------- step 2

  private static Outcome authenticate(
      ArtifactRef ref,
      EvaluationRequest request,
      KeyLookup lookup,
      VerifiedResolution resolution,
      JsonLimits documentLimits,
      ByteBudget budget,
      @Nullable RecordSteps recordSteps) {
    Resolution resolved = resolution.resolve(ref);
    return switch (resolved) {
      // REPORT_UNAVAILABLE is off-core's interim code: the specification defines no code for an
      // unresolvable report (https://github.com/open-fitness-framework/off-specification/issues/19)
      case Resolution.NotFound notFound ->
          new Failed(new ReportReason(ReportReasonCode.REPORT_UNAVAILABLE, notFound.message()));
      case Resolution.DigestMismatch mismatch ->
          new Failed(new ReportReason(ReportReasonCode.DIGEST_MISMATCH, mismatch.message()));
      case Resolution.ResourceLimit limit ->
          new Failed(new ReportReason(ReportReasonCode.RESOURCE_LIMIT, limit.message()));
      case Resolution.Verified verified -> {
        if (!budget.add(verified.length())) {
          yield new Failed(
              new ReportReason(ReportReasonCode.RESOURCE_LIMIT, "total byte limit exceeded"));
        }
        Validation<VerifiedReport> report =
            ReportVerifier.verify(verified.bytes(), lookup, documentLimits);
        yield report.isValid()
            ? authenticated(report.value(), request, documentLimits, recordSteps)
            : new Failed(reason(report.violations()));
      }
    };
  }

  /**
   * Steps 3 and 4, the payload fingerprint for step 5 and, if collected, the findings of steps 6
   * and 7. Only the returned outcome stays reachable; the report itself is dropped (PROJ-18).
   */
  private static Authenticated authenticated(
      VerifiedReport report,
      EvaluationRequest request,
      JsonLimits documentLimits,
      @Nullable RecordSteps recordSteps) {
    FitnessReportCredential credential = report.credential();
    List<ReportReason> reasons = check(credential, request);
    RecordSteps.Findings findings =
        recordSteps == null ? null : recordSteps.findings(credential, reasons.isEmpty());
    return new Authenticated(
        new ReportSummary(credential.id(), credential.issuer()),
        reasons,
        fingerprint(report.payloadBytes(), documentLimits),
        findings);
  }

  /**
   * Exactly one reason from the verifier's violations, in the order of §10.2: signature and key,
   * then credential structure, then declared extensions.
   */
  static ReportReason reason(List<Violation> violations) {
    for (Violation v : violations) {
      if (SIGNATURE_CODES.contains(v.code())) {
        ReportReasonCode code =
            v.code() == ViolationCode.UNKNOWN_KEY
                ? ReportReasonCode.UNTRUSTED_ISSUER
                : ReportReasonCode.INVALID_SIGNATURE;
        return reason(code, v);
      }
    }
    for (Violation v : violations) {
      if (v.code() != ViolationCode.UNSUPPORTED_EXTENSION) {
        return reason(structureCode(v.code()), v);
      }
    }
    // only declared extensions are left (AC-14); the list is never empty for an invalid result
    return reason(ReportReasonCode.UNSUPPORTED_EXTENSION, violations.getFirst());
  }

  /**
   * The ViolationCode mapping of a structure violation; context-dependent codes are INVALID_VALUE.
   */
  private static ReportReasonCode structureCode(ViolationCode code) {
    String spec = code.specReasonCode().orElse("INVALID_VALUE");
    return switch (spec) {
      case "RESOURCE_LIMIT" -> ReportReasonCode.RESOURCE_LIMIT;
      case "INVALID_TIME" -> ReportReasonCode.INVALID_TIME;
      default -> ReportReasonCode.INVALID_VALUE;
    };
  }

  private static ReportReason reason(ReportReasonCode code, Violation v) {
    return new ReportReason(code, v.code() + " at \"" + v.pointer() + "\": " + v.message());
  }

  // ---------------------------------------------------------------- steps 3 and 4

  /** All reasons of steps 3 and 4, in the order of AC-20. */
  static List<ReportReason> check(FitnessReportCredential credential, EvaluationRequest request) {
    List<ReportReason> reasons = new ArrayList<>();
    FitnessReport body = credential.offReport();
    // §4.4: all five attributes must be equal
    List<String> differing = differing(body.subject(), request.subject());
    if (!differing.isEmpty()) {
      reasons.add(
          new ReportReason(
              ReportReasonCode.SUBJECT_MISMATCH,
              "the report's subject differs from the request's in "
                  + String.join(", ", differing)));
    }
    // §4.5: exact scope
    if (!body.scope().equals(request.scope())) {
      reasons.add(
          new ReportReason(
              ReportReasonCode.SCOPE_MISMATCH,
              "the report's scope "
                  + body.scope().kind()
                  + " differs from the request's scope "
                  + request.scope().kind()));
    }
    // §6.1: half-open validity interval
    Instant evaluatedAt = request.evaluatedAt();
    Instant validUntil = credential.validUntil();
    if (evaluatedAt.isBefore(credential.validFrom())) {
      reasons.add(
          new ReportReason(
              ReportReasonCode.NOT_YET_VALID,
              "evaluatedAt " + evaluatedAt + " is before validFrom " + credential.validFrom()));
    } else if (validUntil != null && !evaluatedAt.isBefore(validUntil)) {
      reasons.add(
          new ReportReason(
              ReportReasonCode.EXPIRED,
              "evaluatedAt " + evaluatedAt + " is not before validUntil " + validUntil));
    }
    // §6.2: issuedAt <= evaluatedAt is an admission rule; startedAt <= endedAt <= issuedAt is a
    // rule
    // of the report body, which the credential reader already checked (off-specification#33)
    Instant issuedAt = body.issuedAt();
    if (issuedAt.isAfter(evaluatedAt)) {
      reasons.add(
          new ReportReason(
              ReportReasonCode.INVALID_TIME,
              "issuedAt " + issuedAt + " is after evaluatedAt " + evaluatedAt));
    }
    return reasons;
  }

  private static List<String> differing(AssetBinding report, AssetBinding request) {
    List<String> differing = new ArrayList<>();
    if (!report.assetId().equals(request.assetId())) {
      differing.add("assetId");
    }
    if (!report.representationId().equals(request.representationId())) {
      differing.add("representationId");
    }
    if (!report.snapshotId().equals(request.snapshotId())) {
      differing.add("snapshotId");
    }
    if (report.digestKind() != request.digestKind()) {
      differing.add("digestKind");
    }
    if (!report.digest().equals(request.digest())) {
      differing.add("digest");
    }
    return differing;
  }

  // ---------------------------------------------------------------- step 5

  /** The state of every distinct ref after duplicates and equivocation (AC-21 – AC-25). */
  private static Map<ArtifactRef, InventoryEntry> deduplicate(Map<ArtifactRef, Outcome> outcomes) {
    // only authenticated reports take part (AC-23); grouped by exact issuer and id (AC-25)
    Map<Identity, List<ArtifactRef>> groups = new TreeMap<>(IDENTITY_ORDER);
    for (Map.Entry<ArtifactRef, Outcome> e : outcomes.entrySet()) {
      if (e.getValue() instanceof Authenticated a) {
        ReportSummary c = a.summary();
        groups
            .computeIfAbsent(new Identity(c.issuer(), c.id()), k -> new ArrayList<>())
            .add(e.getKey());
      }
    }
    Map<ArtifactRef, ArtifactRef> primaryOf = new HashMap<>();
    Map<ArtifactRef, ReportReason> equivocation = new HashMap<>();
    for (Map.Entry<Identity, List<ArtifactRef>> group : groups.entrySet()) {
      List<ArtifactRef> refs = new ArrayList<>(group.getValue());
      refs.sort(PRIMARY_ORDER);
      Set<String> payloads = new HashSet<>();
      for (ArtifactRef ref : refs) {
        Authenticated a = (Authenticated) Objects.requireNonNull(outcomes.get(ref));
        payloads.add(a.fingerprint());
      }
      if (payloads.size() == 1) {
        for (ArtifactRef ref : refs) {
          primaryOf.put(ref, refs.getFirst());
        }
      } else {
        ReportReason reason =
            new ReportReason(
                ReportReasonCode.REPORT_ID_EQUIVOCATION,
                "issuer "
                    + group.getKey().issuer()
                    + " signed "
                    + payloads.size()
                    + " different payloads with report id "
                    + group.getKey().id()
                    + " ("
                    + String.join(", ", refs.stream().map(ArtifactRef::id).toList())
                    + ")");
        for (ArtifactRef ref : refs) {
          equivocation.put(ref, reason);
        }
      }
    }

    Map<ArtifactRef, InventoryEntry> states = new HashMap<>();
    for (Map.Entry<ArtifactRef, Outcome> e : outcomes.entrySet()) {
      ArtifactRef ref = e.getKey();
      InventoryEntry state =
          switch (e.getValue()) {
            case Failed f -> new InventoryEntry.Excluded(ref, List.of(f.reason()), null);
            case Authenticated a -> {
              ReportReason quarantine = equivocation.get(ref);
              ArtifactRef primary = primaryOf.getOrDefault(ref, ref);
              if (quarantine != null) {
                List<ReportReason> reasons = new ArrayList<>(a.reasons());
                reasons.add(quarantine);
                yield new InventoryEntry.Quarantined(ref, reasons, a.summary());
              } else if (!primary.equals(ref)) {
                yield new InventoryEntry.Duplicate(ref, primary);
              } else if (a.reasons().isEmpty()) {
                yield new InventoryEntry.Applicable(ref, a.summary());
              } else {
                yield new InventoryEntry.Excluded(ref, a.reasons(), a.summary());
              }
            }
          };
      states.put(ref, state);
    }
    return states;
  }

  /**
   * The SHA-256 of the JCS form of an authenticated payload: equal fingerprints mean JCS-equal
   * payloads. Verified payloads are strict JSON with integer-only numbers, so JCS always succeeds;
   * the raw bytes are a deterministic fallback.
   */
  private static String fingerprint(byte[] payload, JsonLimits documentLimits) {
    byte[] bytes = payload;
    Validation<JsonValue> tree = OffJson.parse(payload, documentLimits);
    if (tree.isValid()) {
      Validation<byte[]> jcs = Jcs.write(tree.value());
      if (jcs.isValid()) {
        bytes = jcs.value();
      }
    }
    return Digests.sha256(bytes).value();
  }
}
