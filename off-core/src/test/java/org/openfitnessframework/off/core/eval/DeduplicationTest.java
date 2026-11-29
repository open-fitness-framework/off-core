package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;

/** Step 5: duplicates and equivocation (§10.1, §10.2; AC-21 – AC-25). */
class DeduplicationTest {

  static final String A = "https://validator.example/reports/a.jwt";
  static final String B = "https://validator.example/reports/b.jwt";
  static final String C = "https://validator.example/reports/c.jwt";

  /** A.2 with another validFrom: same issuer and id, different payload. */
  static JsonValue variant() {
    return a2With("/validFrom", "\"2026-11-02T10:00:01Z\"");
  }

  static ArtifactRef first(ArtifactRef x, ArtifactRef y) {
    return ReportSteps.PRIMARY_ORDER.compare(x, y) <= 0 ? x : y;
  }

  @Test
  @DisplayName("§10.1 AC-21: the same ArtifactRef twice counts once; the second is a duplicate")
  void sameRefTwice() {
    Case c = new Case();
    ArtifactRef ref = c.report(A, sign(a2()));
    c.reference(ref);
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory.get(0)).isInstanceOf(InventoryEntry.Applicable.class);
    assertThat(inventory.get(1)).isEqualTo(new InventoryEntry.Duplicate(ref, ref));
  }

  @Test
  @DisplayName("§10.1 AC-21: the same unavailable ArtifactRef twice: excluded once, then duplicate")
  void sameUnavailableRefTwice() {
    ArtifactRef ref = pin(A, new byte[] {1});
    List<InventoryEntry> inventory =
        new Case().reference(ref).reference(ref).prepared().inventory();
    assertThat(reasons(inventory.get(0))).containsExactly("REPORT_UNAVAILABLE");
    assertThat(inventory.get(1)).isEqualTo(new InventoryEntry.Duplicate(ref, ref));
  }

  @Test
  @DisplayName(
      "§10.2 AC-21: JCS-equal payloads with the same issuer and id: the ref first by digest value is"
          + " the primary")
  void jcsEqualPayloads() {
    Case c = new Case();
    ArtifactRef x = c.report(A, sign(a2()));
    ArtifactRef y = c.report(B, signSpaced(a2()));
    ArtifactRef primary = first(x, y);
    ArtifactRef other = primary.equals(x) ? y : x;
    List<InventoryEntry> inventory = c.prepared().inventory();
    InventoryEntry primaryEntry = inventory.get(primary.equals(x) ? 0 : 1);
    InventoryEntry otherEntry = inventory.get(primary.equals(x) ? 1 : 0);
    assertThat(primaryEntry).isInstanceOf(InventoryEntry.Applicable.class);
    assertThat(primaryEntry.ref()).isEqualTo(primary);
    assertThat(otherEntry).isEqualTo(new InventoryEntry.Duplicate(other, primary));
  }

  @Test
  @DisplayName("§10.2 AC-21: equal digests (same bytes, two ids): the primary is the smaller id")
  void sameDigestTwoIds() {
    byte[] jws = sign(a2());
    Case c = new Case();
    ArtifactRef b = c.report(B, jws);
    ArtifactRef a = c.report(A, jws);
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory.get(0)).isEqualTo(new InventoryEntry.Duplicate(b, a));
    assertThat(inventory.get(1)).isInstanceOf(InventoryEntry.Applicable.class);
  }

  @Test
  @DisplayName("§10.1 AC-21: a later occurrence of a duplicate ref names the group's primary")
  void repeatedDuplicate() {
    Case c = new Case();
    ArtifactRef x = c.report(A, sign(a2()));
    ArtifactRef y = c.report(B, signSpaced(a2()));
    ArtifactRef primary = first(x, y);
    ArtifactRef other = primary.equals(x) ? y : x;
    c.reference(other);
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory.get(2)).isEqualTo(new InventoryEntry.Duplicate(other, primary));
  }

  @Test
  @DisplayName(
      "§10.2 AC-22: same issuer and id with different payloads → both quarantined"
          + " REPORT_ID_EQUIVOCATION")
  void equivocation() {
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(B, sign(variant()));
    List<InventoryEntry> inventory = c.prepared().inventory();
    for (InventoryEntry entry : inventory) {
      assertThat(entry).isInstanceOf(InventoryEntry.Quarantined.class);
      assertThat(reasons(entry)).containsExactly("REPORT_ID_EQUIVOCATION");
      assertThat(((InventoryEntry.Quarantined) entry).report().credential().id())
          .isEqualTo(REPORT_ID);
    }
    assertThat(((InventoryEntry.Quarantined) inventory.get(0)).reasons().getFirst().message())
        .contains(A)
        .contains(B)
        .contains("2 different payloads");
  }

  @Test
  @DisplayName(
      "§10.2 AC-22 / EC-5: three variants, two JCS-equal and one different → all three quarantined;"
          + " a repeated ref too")
  void threeVariants() {
    Case c = new Case();
    ArtifactRef a = c.report(A, sign(a2()));
    c.report(B, signSpaced(a2()));
    c.report(C, sign(variant()));
    c.reference(a);
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory).hasSize(4);
    assertThat(inventory)
        .allSatisfy(e -> {
          assertThat(e).isInstanceOf(InventoryEntry.Quarantined.class);
          assertThat(reasons(e)).containsExactly("REPORT_ID_EQUIVOCATION");
        });
    assertThat(inventory.get(3).ref()).isEqualTo(a);
  }

  @Test
  @DisplayName(
      "§10.2 AC-23: a forged variant takes no part; the authenticated report stays applicable")
  void forgedVariant() {
    byte[] forged = sign(variant());
    forged[forged.length - 2] = (byte) (forged[forged.length - 2] == 'A' ? 'B' : 'A');
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(B, forged);
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory.get(0)).isInstanceOf(InventoryEntry.Applicable.class);
    assertThat(reasons(inventory.get(1))).containsExactly("INVALID_SIGNATURE");
  }

  @Test
  @DisplayName(
      "§10.2 AC-24 / EC-6: variants differing only in validUntil → both quarantined; the expired one"
          + " also EXPIRED")
  void expiredVariant() {
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(B, sign(a2With("/validUntil", "\"2026-11-20T00:00:00Z\"")));
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory.get(0)).isInstanceOf(InventoryEntry.Quarantined.class);
    assertThat(reasons(inventory.get(0))).containsExactly("REPORT_ID_EQUIVOCATION");
    assertThat(inventory.get(1)).isInstanceOf(InventoryEntry.Quarantined.class);
    assertThat(reasons(inventory.get(1))).containsExactly("EXPIRED", "REPORT_ID_EQUIVOCATION");
  }

  @Test
  @DisplayName(
      "§10.2 AC-24: an excluded authenticated report still deduplicates; its duplicate names it")
  void excludedPrimary() {
    Case c =
        new Case()
            .request(r ->
                with(
                    r,
                    "/subject/snapshotId",
                    "\"https://data.city.example/buildings/snapshots/2026-10-01\""));
    ArtifactRef x = c.report(A, sign(a2()));
    ArtifactRef y = c.report(B, signSpaced(a2()));
    ArtifactRef primary = first(x, y);
    List<InventoryEntry> inventory = c.prepared().inventory();
    InventoryEntry primaryEntry = inventory.get(primary.equals(x) ? 0 : 1);
    InventoryEntry otherEntry = inventory.get(primary.equals(x) ? 1 : 0);
    assertThat(reasons(primaryEntry)).containsExactly("SUBJECT_MISMATCH");
    assertThat(otherEntry).isInstanceOf(InventoryEntry.Duplicate.class);
    assertThat(((InventoryEntry.Duplicate) otherEntry).primary()).isEqualTo(primary);
  }

  @Test
  @DisplayName("§10.2 AC-25: the same report id from two different issuers is no equivocation")
  void differentIssuers() {
    JsonObject policy = (JsonObject) EvalFixtures.policy();
    JsonArray issuers = (JsonArray) Objects.requireNonNull(policy.members().get("trustedIssuers"));
    JsonObject first = (JsonObject) issuers.elements().getFirst();
    String kid2 = OTHER_ISSUER + "#key-2";
    JsonValue other =
        json(
            "{\"issuer\":\""
                + OTHER_ISSUER
                + "\",\"keys\":[{\"id\":\""
                + kid2
                + "\",\"algorithm\":\"ES256\",\"key\":{\"kty\":\"EC\",\"crv\":\"P-256\","
                + "\"x\":\"Tk9FtZx87vUaj3vFh2YS5PsjeBhutbJ70k4PjZXJDyc\","
                + "\"y\":\"dXiSY0ElzmNesi83YhfhWHFbu_cQxFJWXEX2uBaCWXM\"}}],"
                + "\"allowedDefinitions\":["
                + jcsText(
                    ((JsonArray) Objects.requireNonNull(first.members().get("allowedDefinitions")))
                        .elements()
                        .getFirst())
                + "]}");
    Case c =
        new Case().policy(with(policy, "/trustedIssuers", new JsonArray(List.of(first, other))));
    c.report(A, sign(a2()));
    c.report(B, sign(jcs(a2With("/issuer", "\"" + OTHER_ISSUER + "\"")), kid2, 2));
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory).allMatch(e -> e instanceof InventoryEntry.Applicable);
  }

  private static String jcsText(JsonValue value) {
    return new String(jcs(value), java.nio.charset.StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName(
      "§10.2 AC-25: a report naming another in corrects changes nothing; both stay applicable")
  void correctsHasNoEffect() {
    Case c = new Case();
    c.report(A, sign(a2()));
    c.report(
        B,
        sign(
            with(
                a2With("/id", "\"https://validator.example/reports/2026-0043\""),
                "/credentialSubject/offReport/corrects",
                "\"" + REPORT_ID + "\"")));
    List<InventoryEntry> inventory = c.prepared().inventory();
    assertThat(inventory).hasSize(2).allMatch(e -> e instanceof InventoryEntry.Applicable);
  }
}
