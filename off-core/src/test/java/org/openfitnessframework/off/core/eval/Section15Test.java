package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Extensions;

/** The §15.1 cases that belong to steps 1–5 (AC-32). */
class Section15Test {

  static final String A = "https://validator.example/reports/a.jwt";
  static final String B = "https://validator.example/reports/b.jwt";

  @Test
  @DisplayName("§15.1 Core: Old snapshot → exclude with SUBJECT_MISMATCH")
  void oldSnapshot() {
    Case c =
        new Case()
            .request(r ->
                with(
                    r,
                    "/subject/snapshotId",
                    "\"https://data.city.example/buildings/snapshots/2026-11-15\""));
    c.report(A, sign(a2()));
    assertThat(reasons(c.only())).containsExactly("SUBJECT_MISMATCH");
  }

  @Test
  @DisplayName("§15.1 Core: Different representation → exclude with SUBJECT_MISMATCH")
  void differentRepresentation() {
    Case c =
        new Case()
            .request(r ->
                with(
                    r,
                    "/subject/representationId",
                    "\"https://data.city.example/buildings/shapefile\""));
    c.report(A, sign(a2()));
    assertThat(reasons(c.only())).containsExactly("SUBJECT_MISMATCH");
  }

  @Test
  @DisplayName("§15.1 Core: evaluatedAt equals validUntil → exclude as EXPIRED")
  void evaluatedAtEqualsValidUntil() {
    Case c = new Case().request(r -> with(r, "/evaluatedAt", "\"2027-11-02T10:00:00Z\""));
    c.report(A, sign(a2()));
    assertThat(reasons(c.only())).containsExactly("EXPIRED");
  }

  @Test
  @DisplayName("§15.1 Core: Reordered or identical duplicated reports → same inventory")
  void reorderedOrDuplicated() {
    Case c = new Case();
    ArtifactRef a = c.report(A, sign(a2()));
    ArtifactRef b =
        c.report(B, sign(a2With("/id", "\"https://validator.example/reports/2026-0043\"")));
    Map<ArtifactRef, String> once = states(c.prepared().inventory());

    c.reports.clear();
    c.reports.addAll(List.of(b, a, b, a));
    List<InventoryEntry> repeated = c.prepared().inventory();
    assertThat(repeated.stream().filter(e -> e instanceof InventoryEntry.Applicable)).hasSize(2);
    assertThat(repeated.stream().filter(e -> e instanceof InventoryEntry.Duplicate)).hasSize(2);
    Map<ArtifactRef, String> primaries = new HashMap<>();
    for (InventoryEntry e : repeated) {
      if (e instanceof InventoryEntry.Applicable) {
        primaries.put(e.ref(), "applicable");
      }
    }
    assertThat(primaries).isEqualTo(once);
  }

  private static Map<ArtifactRef, String> states(List<InventoryEntry> inventory) {
    Map<ArtifactRef, String> states = new HashMap<>();
    for (InventoryEntry e : inventory) {
      states.put(e.ref(), e instanceof InventoryEntry.Applicable ? "applicable" : e.toString());
    }
    return states;
  }

  @Test
  @DisplayName(
      "§15.1 Core: Same issuer and id with different authenticated payloads → quarantine,"
          + " REPORT_ID_EQUIVOCATION")
  void equivocation() {
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(B, sign(a2With("/validFrom", "\"2026-11-02T10:00:01Z\"")));
    List<InventoryEntry> inventory = new ArrayList<>(c.prepared().inventory());
    assertThat(inventory)
        .allSatisfy(e -> {
          assertThat(e).isInstanceOf(InventoryEntry.Quarantined.class);
          assertThat(reasons(e)).containsExactly("REPORT_ID_EQUIVOCATION");
        });
    Collections.reverse(c.reports);
    assertThat(c.prepared().inventory()).allMatch(e -> e instanceof InventoryEntry.Quarantined);
  }

  @Test
  @DisplayName(
      "§15.1 Core: Valid trusted pass and invalidly signed fail → the valid report stays applicable")
  void validPassAndInvalidlySignedFail() {
    byte[] fail =
        sign(a2With("/credentialSubject/offReport/assertions/0/result/outcome", "\"earl:failed\""));
    fail[fail.length - 2] = (byte) (fail[fail.length - 2] == 'A' ? 'B' : 'A');
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(B, fail);
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory.get(0)).isInstanceOf(InventoryEntry.Applicable.class);
    assertThat(reasons(inventory.get(1))).containsExactly("INVALID_SIGNATURE");
  }

  @Test
  @DisplayName(
      "§15.1 Core: unsupported extension in profile → evaluation error UNSUPPORTED_EXTENSION")
  void unsupportedExtensionInProfile() {
    Case c =
        new Case()
            .profile(
                with(EvalFixtures.profile(), "/requiredExtensions", "[\"" + Extensions.E3 + "\"]"));
    c.report(A, sign(a2()));
    assertThat(codes(c.errors())).isEqualTo("UNSUPPORTED_EXTENSION");
  }

  @Test
  @DisplayName(
      "§15.1 Core: unsupported extension in policy → evaluation error UNSUPPORTED_EXTENSION")
  void unsupportedExtensionInPolicy() {
    Case c =
        new Case()
            .policy(
                with(EvalFixtures.policy(), "/requiredExtensions", "[\"" + Extensions.E2 + "\"]"));
    c.report(A, sign(a2()));
    assertThat(codes(c.errors())).isEqualTo("UNSUPPORTED_EXTENSION");
  }

  @Test
  @DisplayName(
      "§15.1 Core: Report names an earlier report in corrects → both evaluated on their own")
  void corrects() {
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(
        B,
        sign(
            with(
                a2With("/id", "\"https://validator.example/reports/2026-0043\""),
                "/credentialSubject/offReport/corrects",
                "\"" + REPORT_ID + "\"")));
    assertThat(c.prepared().inventory()).allMatch(e -> e instanceof InventoryEntry.Applicable);
  }
}
