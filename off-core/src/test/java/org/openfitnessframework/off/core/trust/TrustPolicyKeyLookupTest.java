package org.openfitnessframework.off.core.trust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.trust.TrustFixtures.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.jose.KeyLookup;
import org.openfitnessframework.off.core.jose.P256PublicKey;
import org.openfitnessframework.off.core.model.TrustPolicy;

class TrustPolicyKeyLookupTest {

  static TrustPolicy twoIssuers() {
    return policy("", a2Issuer(), issuer(OTHER, OTHER_KID, X1, Y1, DEF_SCHEMA));
  }

  @Test
  @DisplayName(
      "§8.2 AC-1: the lookup implements KeyLookup and returns the pinned key for issuer+kid")
  void returnsPinnedKey() {
    KeyLookup lookup = TrustPolicies.keyLookup(twoIssuers());
    assertThat(lookup.find(ISSUER, KID, "ES256")).contains(P256PublicKey.fromCoordinates(X3, Y3));
    assertThat(lookup.find(OTHER, OTHER_KID, "ES256"))
        .contains(P256PublicKey.fromCoordinates(X1, Y1));
    assertThat(TrustPolicies.keyLookup(twoIssuers()).size()).isEqualTo(2);
  }

  @Test
  @DisplayName("§8.2 AC-1: issuer and kid are matched as exact strings, no normalisation")
  void exactStrings() {
    KeyLookup lookup = TrustPolicies.keyLookup(twoIssuers());
    assertThat(lookup.find(ISSUER + "/", KID, "ES256")).isEmpty();
    assertThat(lookup.find("HTTPS://validator.example/issuer", KID, "ES256")).isEmpty();
    assertThat(lookup.find(ISSUER, KID.toUpperCase(java.util.Locale.ROOT), "ES256")).isEmpty();
    assertThat(lookup.find(ISSUER, "https://validator.example/issuer#key-1 ", "ES256")).isEmpty();
  }

  @Test
  @DisplayName("§8.2 AC-2: unknown issuer, another issuer's kid and other alg give no key")
  void noKey() {
    KeyLookup lookup = TrustPolicies.keyLookup(twoIssuers());
    assertThat(lookup.find("https://unknown.example/issuer", KID, "ES256")).isEmpty();
    assertThat(lookup.find(ISSUER, OTHER_KID, "ES256")).isEmpty();
    assertThat(lookup.find(OTHER, KID, "ES256")).isEmpty();
    for (String alg : List.of("ES384", "RS256", "none", "es256", "")) {
      assertThat(lookup.find(ISSUER, KID, alg)).as(alg).isEmpty();
    }
  }

  @Test
  @DisplayName("§8.2 AC-3: two lookups over the same policy answer identically, also concurrently")
  void identicalAndThreadSafe() throws Exception {
    TrustPolicyKeyLookup first = TrustPolicies.keyLookup(twoIssuers());
    TrustPolicyKeyLookup second = TrustPolicies.keyLookup(twoIssuers());
    assertThat(first.find(ISSUER, KID, "ES256")).isEqualTo(second.find(ISSUER, KID, "ES256"));
    assertThat(first.find(OTHER, KID, "ES256")).isEqualTo(second.find(OTHER, KID, "ES256"));
    assertThat(first.toString())
        .isEqualTo(second.toString())
        .isEqualTo(
            "TrustPolicyKeyLookup[https://other.example/issuer https://other.example/issuer#key-1,"
                + " https://validator.example/issuer https://validator.example/issuer#key-1]");
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Optional<P256PublicKey>>> futures = new ArrayList<>();
      for (int i = 0; i < 200; i++) {
        futures.add(pool.submit(() -> first.find(ISSUER, KID, "ES256")));
      }
      for (Future<Optional<P256PublicKey>> f : futures) {
        assertThat(f.get()).contains(P256PublicKey.fromCoordinates(X3, Y3));
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  @DisplayName("§8.2 EC-8: several keys of one issuer are each found by their own kid")
  void severalKeysOfOneIssuer() {
    String entry =
        "{\"issuer\":\""
            + ISSUER
            + "\",\"keys\":[{\"id\":\""
            + ISSUER
            + "#k1\",\"algorithm\":\"ES256\",\"key\":{\"kty\":\"EC\","
            + "\"crv\":\"P-256\",\"x\":\""
            + X1
            + "\",\"y\":\""
            + Y1
            + "\"}},{\"id\":\""
            + ISSUER
            + "#k2\",\"algorithm\":\"ES256\",\"key\":{\"kty\":\"EC\","
            + "\"crv\":\"P-256\",\"x\":\""
            + X3
            + "\",\"y\":\""
            + Y3
            + "\"}}],\"allowedDefinitions\":["
            + DEF_SCHEMA
            + "]}";
    KeyLookup lookup = TrustPolicies.keyLookup(policy("", entry));
    assertThat(lookup.find(ISSUER, ISSUER + "#k1", "ES256"))
        .contains(P256PublicKey.fromCoordinates(X1, Y1));
    assertThat(lookup.find(ISSUER, ISSUER + "#k2", "ES256"))
        .contains(P256PublicKey.fromCoordinates(X3, Y3));
  }

  @Test
  @DisplayName("§8.2: null arguments are programming errors")
  void nulls() {
    KeyLookup lookup = TrustPolicies.keyLookup(twoIssuers());
    assertThatThrownBy(() -> TrustPolicies.keyLookup(nullPolicy()))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> lookup.find(nullString(), KID, "ES256"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> lookup.find(ISSUER, nullString(), "ES256"))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> lookup.find(ISSUER, KID, nullString()))
        .isInstanceOf(NullPointerException.class);
  }

  @SuppressWarnings("NullAway")
  private static TrustPolicy nullPolicy() {
    return null;
  }

  @SuppressWarnings("NullAway")
  private static String nullString() {
    return null;
  }
}
