package org.openfitnessframework.off.core.eval;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * What happened to one entry of {@code reportResources} (OFF 0.3 §10.2, §11): exactly one of {@link
 * Applicable}, {@link Excluded}, {@link Duplicate} or {@link Quarantined}.
 *
 * <p>An entry for an authenticated report exposes a {@link ReportSummary} ({@code id} and {@code
 * issuer}), never the payload, the credential or its records.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.2, §11</a>
 */
public sealed interface InventoryEntry {

  /**
   * Returns the entry of {@code reportResources}.
   *
   * @return the reference exactly as in the request
   */
  ArtifactRef ref();

  /**
   * The report is authenticated, about the requested subject and scope, valid at {@code
   * evaluatedAt}, and the primary of its duplicates.
   *
   * @param ref the entry of {@code reportResources}
   * @param report the summary of the authenticated report ({@code id} and {@code issuer})
   */
  record Applicable(ArtifactRef ref, ReportSummary report) implements InventoryEntry {
    /** Creates the entry. */
    public Applicable {
      Objects.requireNonNull(ref, "ref");
      Objects.requireNonNull(report, "report");
    }
  }

  /**
   * The report is excluded.
   *
   * @param ref the entry of {@code reportResources}
   * @param reasons the reasons, at least one: exactly one if step 2 failed, otherwise all reasons
   *     of steps 3 and 4 in the order {@code SUBJECT_MISMATCH}, {@code SCOPE_MISMATCH}, {@code
   *     NOT_YET_VALID} or {@code EXPIRED}, {@code INVALID_TIME}
   * @param report the summary of the authenticated report if step 2 passed, otherwise {@code null}
   */
  record Excluded(ArtifactRef ref, List<ReportReason> reasons, @Nullable ReportSummary report)
      implements InventoryEntry {
    /**
     * Creates the entry.
     *
     * @throws IllegalArgumentException if there is no reason
     */
    public Excluded {
      Objects.requireNonNull(ref, "ref");
      reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
      if (reasons.isEmpty()) {
        throw new IllegalArgumentException("an excluded report needs at least one reason");
      }
    }

    /**
     * Returns the summary of the authenticated report, if step 2 passed.
     *
     * @return the summary, or empty if the report was not authenticated
     */
    public Optional<ReportSummary> authenticated() {
      return Optional.ofNullable(report);
    }
  }

  /**
   * The report is identical to another one and counts once (§10.1, §10.2): the same {@code
   * ArtifactRef}, or an authenticated payload JCS-equal to the primary's with the same issuer and
   * {@code id}.
   *
   * @param ref the entry of {@code reportResources}
   * @param primary the entry that carries the state; it sorts first by digest value, then {@code
   *     id}
   */
  record Duplicate(ArtifactRef ref, ArtifactRef primary) implements InventoryEntry {
    /** Creates the entry. */
    public Duplicate {
      Objects.requireNonNull(ref, "ref");
      Objects.requireNonNull(primary, "primary");
    }
  }

  /**
   * The report is one of several authenticated variants with the same issuer and {@code id} but
   * different payloads (§10.2).
   *
   * @param ref the entry of {@code reportResources}
   * @param reasons the reasons of steps 3 and 4, then {@code REPORT_ID_EQUIVOCATION}
   * @param report the summary of the authenticated report
   */
  record Quarantined(ArtifactRef ref, List<ReportReason> reasons, ReportSummary report)
      implements InventoryEntry {
    /**
     * Creates the entry.
     *
     * @throws IllegalArgumentException if there is no reason
     */
    public Quarantined {
      Objects.requireNonNull(ref, "ref");
      Objects.requireNonNull(report, "report");
      reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
      if (reasons.isEmpty()) {
        throw new IllegalArgumentException("a quarantined report needs at least one reason");
      }
    }
  }
}
