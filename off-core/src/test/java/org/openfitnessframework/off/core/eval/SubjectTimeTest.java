package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openfitnessframework.off.core.json.JsonValue;

/** Steps 3 and 4: subject, scope and time (§4.4, §4.5, §6.1, §10.2; AC-16 – AC-20). */
class SubjectTimeTest {

  static final String JWT = "https://validator.example/reports/r.jwt";

  /** A case with one report signed from the payload, evaluated at the given instant. */
  private static Case at(String evaluatedAt, JsonValue payload) {
    Case c = new Case().request(r -> with(r, "/evaluatedAt", "\"" + evaluatedAt + "\""));
    c.report(JWT, sign(payload));
    return c;
  }

  private static void assertApplicable(InventoryEntry entry) {
    assertThat(entry).isInstanceOf(InventoryEntry.Applicable.class);
  }

  private static void assertExcluded(InventoryEntry entry, String... codes) {
    assertThat(entry).isInstanceOf(InventoryEntry.Excluded.class);
    assertThat(reasons(entry)).containsExactly(codes);
    // authenticated before steps 3 and 4: the report is kept for the later steps
    assertThat(((InventoryEntry.Excluded) entry).authenticated()).isPresent();
  }

  /**
   * §6.2, §6.3: a body whose times are out of order is invalid; the report is not authenticated.
   */
  private static void assertInvalidBody(InventoryEntry entry, String field) {
    assertThat(entry).isInstanceOf(InventoryEntry.Excluded.class);
    assertThat(reasons(entry)).containsExactly("INVALID_TIME");
    assertThat(((InventoryEntry.Excluded) entry).authenticated()).isEmpty();
    assertThat(((InventoryEntry.Excluded) entry).reasons().getFirst().message())
        .contains("VALIDITY_ORDER")
        .contains(field);
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource({
    "assetId, '\"https://data.city.example/other\"'",
    "representationId, '\"https://data.city.example/buildings/shapefile\"'",
    "snapshotId, '\"https://data.city.example/buildings/snapshots/2026-10-01\"'",
    "digestKind, '\"manifest\"'",
    "digest, '{\"algorithm\":\"sha-256\",\"value\":\""
        + "0000000000000000000000000000000000000000000000000000000000000000\"}'"
  })
  @DisplayName("§4.4 AC-16: an asset binding differing in one attribute → SUBJECT_MISMATCH")
  void subjectMismatch(String attribute, String value) {
    Case c = new Case().request(r -> with(r, "/subject/" + attribute, value));
    c.report(JWT, sign(a2()));
    InventoryEntry entry = c.only();
    assertExcluded(entry, "SUBJECT_MISMATCH");
    assertThat(((InventoryEntry.Excluded) entry).reasons().getFirst().message())
        .endsWith(attribute);
  }

  @Test
  @DisplayName("§4.4 AC-16: the message names every differing attribute")
  void subjectMismatchAll() {
    Case c =
        new Case()
            .request(r ->
                with(
                    r,
                    "/subject",
                    "{\"assetId\":\"https://a.example/a\",\"representationId\":\"https://a.example/r\","
                        + "\"snapshotId\":\"https://a.example/s\",\"digestKind\":\"manifest\","
                        + "\"digest\":{\"algorithm\":\"sha-256\",\"value\":\""
                        + "1".repeat(64)
                        + "\"}}"));
    c.report(JWT, sign(a2()));
    InventoryEntry entry = c.only();
    assertExcluded(entry, "SUBJECT_MISMATCH");
    assertThat(((InventoryEntry.Excluded) entry).reasons().getFirst().message())
        .contains("assetId, representationId, snapshotId, digestKind, digest");
  }

  @Test
  @DisplayName("§4.5 AC-17: the core scope of report and request is whole and matches")
  void scopeWholeMatches() {
    assertApplicable(at("2026-11-28T12:00:00Z", a2()).only());
  }

  @Test
  @DisplayName("§6.1 / §10.2 AC-18: evaluatedAt before validFrom → NOT_YET_VALID")
  void notYetValid() {
    JsonValue payload = a2With("/validFrom", "\"2026-11-29T00:00:00Z\"");
    assertExcluded(at("2026-11-28T12:00:00Z", payload).only(), "NOT_YET_VALID");
  }

  @Test
  @DisplayName("§6.1 / §10.2 AC-18: evaluatedAt equal to validFrom is valid (inclusive)")
  void validFromInclusive() {
    assertApplicable(at("2026-11-02T10:00:00Z", a2()).only());
  }

  @Test
  @DisplayName("§6.1 / §10.2 AC-18: evaluatedAt equal to validUntil → EXPIRED (exclusive)")
  void validUntilExclusive() {
    assertExcluded(at("2027-11-02T10:00:00Z", a2()).only(), "EXPIRED");
    assertExcluded(at("2028-01-01T00:00:00Z", a2()).only(), "EXPIRED");
    assertApplicable(at("2027-11-02T09:59:59Z", a2()).only());
  }

  @Test
  @DisplayName("§6.1 AC-18: without validUntil there is no expiry")
  void noValidUntil() {
    assertApplicable(at("2099-01-01T00:00:00Z", without(a2(), "/validUntil")).only());
  }

  @Test
  @DisplayName("§6.2 (off-specification#33): startedAt after endedAt → invalid body, INVALID_TIME")
  void startedAfterEnded() {
    JsonValue payload =
        a2With("/credentialSubject/offReport/assessment/startedAt", "\"2026-11-02T09:59:00Z\"");
    assertInvalidBody(at("2026-11-28T12:00:00Z", payload).only(), "startedAt");
  }

  @Test
  @DisplayName("§10.2 AC-19: startedAt before endedAt is valid")
  void startedBeforeEnded() {
    JsonValue payload =
        a2With("/credentialSubject/offReport/assessment/startedAt", "\"2026-11-02T09:00:00Z\"");
    assertApplicable(at("2026-11-28T12:00:00Z", payload).only());
  }

  @Test
  @DisplayName(
      "§6.2 (off-specification#33) EC-9: endedAt after issuedAt → invalid body, INVALID_TIME;"
          + " startedAt absent")
  void endedAfterIssued() {
    JsonValue payload =
        a2With("/credentialSubject/offReport/assessment/endedAt", "\"2026-11-02T10:00:01Z\"");
    assertInvalidBody(at("2026-11-28T12:00:00Z", payload).only(), "endedAt");
  }

  @Test
  @DisplayName("§10.2 AC-19: issuedAt after evaluatedAt → INVALID_TIME")
  void issuedAfterEvaluated() {
    JsonValue payload = a2With("/credentialSubject/offReport/issuedAt", "\"2026-11-29T00:00:00Z\"");
    InventoryEntry entry = at("2026-11-28T12:00:00Z", payload).only();
    assertExcluded(entry, "INVALID_TIME");
    assertThat(((InventoryEntry.Excluded) entry).reasons().getFirst().message())
        .contains("issuedAt");
  }

  @Test
  @DisplayName("§10.2 EC-8: issuedAt equal to evaluatedAt is valid")
  void issuedEqualsEvaluated() {
    assertApplicable(at("2026-11-02T10:00:00Z", a2()).only());
  }

  @Test
  @DisplayName(
      "§6.2 (off-specification#33): a body with several broken time orders is invalid before"
          + " steps 3 and 4, with one INVALID_TIME")
  void severalTimeOrders() {
    JsonValue payload =
        with(
            with(
                a2With(
                    "/credentialSubject/offReport/assessment/startedAt",
                    "\"2026-11-30T00:00:00Z\""),
                "/credentialSubject/offReport/assessment/endedAt",
                "\"2026-11-29T00:00:00Z\""),
            "/credentialSubject/offReport/issuedAt",
            "\"2026-11-28T13:00:00Z\"");
    assertInvalidBody(at("2026-11-28T12:00:00Z", payload).only(), "startedAt");
  }

  @Test
  @DisplayName(
      "§10.2 AC-20: all reasons of steps 3 and 4 in the order SUBJECT_MISMATCH, NOT_YET_VALID,"
          + " INVALID_TIME")
  void allReasonsInOrder() {
    Case c =
        new Case()
            .request(r ->
                with(
                    with(r, "/evaluatedAt", "\"2026-11-01T00:00:00Z\""),
                    "/subject/snapshotId",
                    "\"https://data.city.example/buildings/snapshots/2026-10-01\""));
    c.report(JWT, sign(a2()));
    assertExcluded(c.only(), "SUBJECT_MISMATCH", "NOT_YET_VALID", "INVALID_TIME");
  }

  @Test
  @DisplayName("§10.2 AC-20: EXPIRED and SUBJECT_MISMATCH together")
  void expiredAndSubject() {
    Case c =
        new Case()
            .request(r ->
                with(
                    with(r, "/evaluatedAt", "\"2028-01-01T00:00:00Z\""),
                    "/subject/representationId",
                    "\"https://data.city.example/buildings/shapefile\""));
    c.report(JWT, sign(a2()));
    assertExcluded(c.only(), "SUBJECT_MISMATCH", "EXPIRED");
  }

  @Test
  @DisplayName("§10.2 AC-20: freshness is not checked here (an old assessment stays applicable)")
  void noFreshness() {
    JsonValue payload =
        a2With("/credentialSubject/offReport/assessment/endedAt", "\"2000-01-01T00:00:00Z\"");
    assertApplicable(at("2026-11-28T12:00:00Z", payload).only());
  }
}
