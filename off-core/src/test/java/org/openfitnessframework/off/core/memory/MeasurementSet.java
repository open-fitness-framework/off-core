package org.openfitnessframework.off.core.memory;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.RequirementResult;

/**
 * The seven sets of the measurement run (PROJ-20, "Test sets"), each with its shape, the share of
 * used records and its expected decision.
 *
 * <p>The check of the expected decision reads only the decision (model types unchanged since
 * off-core 0.2.0), so that the same child JVM code measures every target version (AC-6).
 */
enum MeasurementSet {
  /** Shape L, every record used (PROJ-18 gate set). */
  L100(GateSets.Shape.L, 1),
  /** Shape L, every tenth record used. */
  L10(GateSets.Shape.L, 10),
  /** Shape M, every record used. */
  M100(GateSets.Shape.M, 1),
  /** Shape M, every tenth record used (PROJ-18 gate set). */
  M10(GateSets.Shape.M, 10),
  /** Shape L, all used; every report is about another {@code snapshotId} than the request. */
  EXCLUDED(GateSets.Shape.L, 1),
  /** Shape L, all used; all 16 reports have the same {@code id} and 16 different payloads. */
  QUARANTINED(GateSets.Shape.L, 1),
  /** Shape L, all used; one payload signed 16 times. */
  DUPLICATES(GateSets.Shape.L, 1);

  /** The sets for which AC-2 requires completion at 600 MiB on a version with PROJ-18. */
  static final Set<MeasurementSet> MUST_FIT_600 =
      Set.of(L100, M10, EXCLUDED, QUARANTINED, DUPLICATES);

  private final GateSets.Shape shape;
  private final int usedEvery;

  MeasurementSet(GateSets.Shape shape, int usedEvery) {
    this.shape = shape;
    this.usedEvery = usedEvery;
  }

  GateSets.Shape shape() {
    return shape;
  }

  /** Every {@code usedEvery}-th record of a report is used, the others are unused. */
  int usedEvery() {
    return usedEvery;
  }

  /** The set of the given name, or {@code null} if there is none. */
  static @Nullable MeasurementSet byName(String name) {
    for (MeasurementSet set : values()) {
      if (set.name().equals(name)) {
        return set;
      }
    }
    return null;
  }

  /**
   * Checks the decision of one evaluation against the expected decision of the set.
   *
   * @param decision the decision
   * @return {@code null} if it is the expected decision, otherwise what differs
   */
  @Nullable String unexpected(FitnessDecision decision) {
    if (decision.evaluationStatus() != EvaluationStatus.COMPLETED) {
      return "status "
          + decision.evaluationStatus().specName()
          + " instead of completed, errors "
          + decision.errors();
    }
    DecisionResult expected =
        this == EXCLUDED || this == QUARANTINED
            ? DecisionResult.NOT_ASSESSABLE
            : DecisionResult.FIT;
    DecisionResult result = decision.result();
    if (result != expected) {
      return "result "
          + (result == null ? "none" : result.specName())
          + " instead of "
          + expected.specName()
          + firstRequirement(decision);
    }
    return switch (this) {
      case EXCLUDED -> everyReportListed(decision, "SUBJECT_MISMATCH");
      case QUARANTINED -> everyReportListed(decision, "REPORT_ID_EQUIVOCATION");
      case DUPLICATES -> {
        long lines =
            decision.limitations().stream().filter(l -> l.contains(" is a duplicate of ")).count();
        yield lines == GateSets.REPORTS - 1
            ? null
            : lines + " duplicate lines in limitations instead of " + (GateSets.REPORTS - 1);
      }
      default -> null;
    };
  }

  /**
   * Every report is listed with the reason code in the excluded trace of every requirement. The 16
   * reports of QUARANTINED share one {@code id}, so the entries are counted per requirement.
   */
  private static @Nullable String everyReportListed(FitnessDecision decision, String code) {
    List<RequirementResult> results = decision.requirementResults();
    if (results.size() != GateSets.REQUIREMENTS) {
      return results.size() + " requirement results instead of " + GateSets.REQUIREMENTS;
    }
    for (RequirementResult r : results) {
      Set<String> reports = new HashSet<>();
      int entries = 0;
      for (ExcludedTraceEntry e : r.excludedTrace()) {
        if (e.reasons().contains(code)) {
          reports.add(e.report());
          entries++;
        }
      }
      int expectedReports = code.equals("REPORT_ID_EQUIVOCATION") ? 1 : GateSets.REPORTS;
      if (entries != GateSets.REPORTS || reports.size() != expectedReports) {
        return String.format(
            Locale.ROOT,
            "requirement %s lists %d trace entries of %d reports with %s instead of every report",
            r.id(),
            entries,
            reports.size(),
            code);
      }
    }
    return null;
  }

  private static String firstRequirement(FitnessDecision decision) {
    return decision.requirementResults().stream()
        .findFirst()
        .map(r -> "; first requirement " + r.outcome().specName() + " " + r.reasons())
        .orElse("");
  }
}
