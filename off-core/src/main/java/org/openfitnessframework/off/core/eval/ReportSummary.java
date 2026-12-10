package org.openfitnessframework.off.core.eval;

import java.util.Objects;

/**
 * What an {@link InventoryEntry} exposes about an authenticated report: exactly its {@code id} and
 * its {@code issuer}. The payload, the credential and its records are not kept in the inventory, so
 * that an evaluation does not hold every verified report until the caller drops the result.
 *
 * @param id the {@code id} of the authenticated credential (the report identity of traces)
 * @param issuer the {@code issuer} of the authenticated credential
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.2</a>
 */
public record ReportSummary(String id, String issuer) {

  /** Creates the summary. */
  public ReportSummary {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(issuer, "issuer");
  }
}
