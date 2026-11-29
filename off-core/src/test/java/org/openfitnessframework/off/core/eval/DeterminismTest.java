package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.TimeZone;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.RequirementResult;

/** Limitations, trace order and order independence (AC-24 – AC-27). */
class DeterminismTest {

  static final String RA = "https://validator.example/reports/ra";
  static final String RB = "https://validator.example/reports/rb";
  static final String RQ = "https://validator.example/reports/rq";
  static final String RI = "https://validator.example/reports/ri";
  static final String OTHER_DEFINITION =
      "{\"id\": \"https://defs.example.org/off/other/1.0\", \"digest\": {\"algorithm\":"
          + " \"sha-256\", \"value\":"
          + " \"0000000000000000000000000000000000000000000000000000000000000000\"}}";

  /** A request with every kind of inventory entry and an unsatisfiable requirement. */
  private static Case mixed() {
    String width = completenessRequirement("width-completeness", "width", "0.5");
    JsonValue profile = append(profileTree(), "/requirements", width);
    profile =
        with(
            profile,
            "/requirements/2/evidence",
            "{\"allowedIssuers\": [\"https://nobody.example/issuer\"]}");
    Case c = decisionCase().profile(profile);
    c.report("https://store.example/p.jwt", sign(report(RA))); // applicable, PASS
    c.report("https://store.example/d.jwt", signSpaced(report(RA))); // JCS-equal duplicate
    c.report("https://store.example/f.jwt", sign(measurementOnly(RB, "0.97"))); // FAIL
    c.report(RA, sign(jcs(report(RA)), KID, 2)); // INVALID_SIGNATURE, ref id = RA
    c.report("https://store.example/q1.jwt", sign(measurementOnly(RQ, "0.99"))); // quarantined
    c.report("https://store.example/q2.jwt", sign(measurementOnly(RQ, "0.5"))); // quarantined
    c.report(
        "https://store.example/i.jwt",
        sign(
            with(
                measurementOnly(RI, "0.5"),
                "/credentialSubject/offReport/assertions/0/definition",
                OTHER_DEFINITION))); // irrelevant
    return c;
  }

  @Test
  @DisplayName(
      "§11 AC-24: limitations are the two fixed lines, unsatisfiable requirements, sorted"
          + " duplicates, then the irrelevant-report count")
  void limitationsOrder() {
    FitnessDecision d = decide(mixed());
    assertThat(d.limitations()).hasSize(5);
    assertThat(d.limitations().subList(0, 3))
        .containsExactly(
            SUBMITTED_ONLY,
            NO_REVOCATION,
            "Requirement width-completeness: allowedIssuers of the profile names no trusted issuer"
                + " of the policy; no evidence can be admitted.");
    assertThat(d.limitations().get(3))
        .matches(
            "Report https://store\\.example/[pd]\\.jwt is a"
                + " duplicate of https://store\\.example/[pd]\\.jwt and was counted once\\.");
    assertThat(d.limitations().get(4))
        .isEqualTo("1 submitted report(s) contained no record for any requirement.");
  }

  @Test
  @DisplayName("§11 AC-24 / AC-11: several duplicate lines are sorted")
  void duplicateLinesSorted() {
    Case c = decisionCase();
    ArtifactRef z = c.report("https://store.example/z.jwt", sign(report(RA)));
    c.reference(z);
    ArtifactRef b = c.report("https://store.example/b.jwt", sign(measurementOnly(RB, "0.99")));
    c.reference(b);
    FitnessDecision d = decide(c);
    assertThat(d.limitations())
        .containsExactly(
            SUBMITTED_ONLY,
            NO_REVOCATION,
            "Report https://store.example/b.jwt is a duplicate of https://store.example/b.jwt and"
                + " was counted once.",
            "Report https://store.example/z.jwt is a duplicate of https://store.example/z.jwt and"
                + " was counted once.");
  }

  @Test
  @DisplayName(
      "§11 AC-25: trace entries are sorted by report, then assertion with entries without"
          + " assertion first")
  void traceOrder() {
    FitnessDecision d = decide(mixed());
    RequirementResult height = result(d, "height-completeness");
    assertThat(height.acceptedTrace())
        .containsExactly(
            new AcceptedTraceEntry(RA, "heightCompleteness", PredicateResult.PASS),
            new AcceptedTraceEntry(RB, "heightCompleteness", PredicateResult.FAIL));
    assertThat(height.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, null, List.of("INVALID_SIGNATURE")),
            new ExcludedTraceEntry(RQ, null, List.of("REPORT_ID_EQUIVOCATION")),
            new ExcludedTraceEntry(RQ, null, List.of("REPORT_ID_EQUIVOCATION")));
    // the records match height-completeness exactly: no PARAMETERS_MISMATCH here (EC-5)
    RequirementResult width = result(d, "width-completeness");
    assertThat(width.excludedTrace())
        .containsExactly(
            new ExcludedTraceEntry(RA, null, List.of("INVALID_SIGNATURE")),
            new ExcludedTraceEntry(RQ, null, List.of("REPORT_ID_EQUIVOCATION")),
            new ExcludedTraceEntry(RQ, null, List.of("REPORT_ID_EQUIVOCATION")));
  }

  @Test
  @DisplayName("§11 AC-25: entries with equal report and assertion are ordered by their reasons")
  void tieBreaker() {
    List<ExcludedTraceEntry> entries =
        new ArrayList<>(
            List.of(
                new ExcludedTraceEntry(RA, "x", List.of("STALE_ASSESSMENT")),
                new ExcludedTraceEntry(RA, "x", List.of("INVALID_VALUE")),
                new ExcludedTraceEntry(RA, null, List.of("EXPIRED"))));
    entries.sort(DecisionSteps.EXCLUDED_ORDER);
    assertThat(entries)
        .extracting(e -> e.reasons().getFirst())
        .containsExactly("EXPIRED", "INVALID_VALUE", "STALE_ASSESSMENT");
    List<AcceptedTraceEntry> accepted =
        new ArrayList<>(
            List.of(
                new AcceptedTraceEntry(RA, "x", PredicateResult.PASS),
                new AcceptedTraceEntry(RA, "x", PredicateResult.FAIL)));
    accepted.sort(DecisionSteps.ACCEPTED_ORDER);
    assertThat(accepted)
        .extracting(AcceptedTraceEntry::predicate)
        .containsExactly(PredicateResult.FAIL, PredicateResult.PASS);
  }

  @Test
  @DisplayName(
      "§10.1 / §11 / §15.1 AC-26: any permutation of reportResources gives byte-identical JCS")
  void permutations() {
    // one case: ES256 signatures are randomized, so the report bytes are reused
    Case base = mixed();
    String expected = withoutRequestDigest(decide(base));
    List<ArtifactRef> refs = new ArrayList<>(base.reports);
    Random random = new Random(42);
    List<List<ArtifactRef>> orders = new ArrayList<>();
    List<ArtifactRef> reversed = new ArrayList<>(refs);
    Collections.reverse(reversed);
    orders.add(reversed);
    for (int i = 1; i < refs.size(); i++) {
      List<ArtifactRef> rotated = new ArrayList<>(refs);
      Collections.rotate(rotated, i);
      orders.add(rotated);
    }
    for (int i = 0; i < 20; i++) {
      List<ArtifactRef> shuffled = new ArrayList<>(refs);
      Collections.shuffle(shuffled, random);
      orders.add(shuffled);
    }
    for (List<ArtifactRef> order : orders) {
      base.reports.clear();
      base.reports.addAll(order);
      assertThat(withoutRequestDigest(decide(base))).as(order.toString()).isEqualTo(expected);
    }
  }

  /**
   * The JCS text with the request digest removed: another order of reportResources is another
   * request document, so only {@code request.digest} may differ.
   */
  private static String withoutRequestDigest(FitnessDecision d) {
    return text(d).replace(d.request().digest().value(), "<request digest>");
  }

  @Test
  @DisplayName("§11 AC-27: the decision is byte-identical with any default locale and time zone")
  void localeAndTimeZone() {
    Case c = mixed();
    String expected = text(decide(c));
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    try {
      for (String tag : List.of("tr-TR", "ar-SA", "th-TH-u-nu-thai", "de-DE")) {
        for (String tz : List.of("Pacific/Kiritimati", "America/St_Johns", "UTC")) {
          Locale.setDefault(Locale.forLanguageTag(tag));
          TimeZone.setDefault(TimeZone.getTimeZone(tz));
          assertThat(text(decide(c))).as(tag + " " + tz).isEqualTo(expected);
        }
      }
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }
}
