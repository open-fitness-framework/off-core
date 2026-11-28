package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.jose.JoseFixtures.*;

import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.jose.internal.P256;

class KeyLookupTest {

  static final String X1 = "tDY5NpuD_SyaEAeVF-s-hpVtafsANDxg4cdkh32kGEg";
  static final String Y1 = "H-1UUJKIPjH8ygGsZR5YS1Yiqm_E3DhThwf-sZRlhYk";

  @Test
  @DisplayName("§8.1 AC-23: the in-memory lookup matches issuer and kid exactly, only for ES256")
  void exactMatch() {
    P256PublicKey k1 = signer(1).p256PublicKey();
    P256PublicKey k2 = signer(2).p256PublicKey();
    InMemoryKeyLookup lookup =
        InMemoryKeyLookup.builder()
            .add(ISSUER, KID, k1)
            .add(ISSUER, KID_2, signer(2).publicKey())
            .add("https://other.example", KID, k2.toJwk())
            .build();
    assertThat(lookup.size()).isEqualTo(3);
    assertThat(lookup.find(ISSUER, KID, "ES256")).contains(k1);
    assertThat(lookup.find(ISSUER, KID_2, "ES256")).contains(k2);
    assertThat(lookup.find("https://other.example", KID, "ES256")).contains(k2);
    assertThat(lookup.find(ISSUER, KID, "ES384")).isEmpty();
    assertThat(lookup.find(ISSUER, KID, "es256")).isEmpty();
    assertThat(lookup.find(ISSUER + "/", KID, "ES256")).isEmpty();
    assertThat(lookup.find("HTTPS://validator.example/issuer", KID, "ES256")).isEmpty();
    assertThat(lookup.find(ISSUER, KID.toUpperCase(java.util.Locale.ROOT), "ES256")).isEmpty();
    assertThat(lookup.toString()).contains(ISSUER).contains(KID);
  }

  @Test
  @DisplayName("§8.1 AC-23: the same (issuer, kid) twice is rejected")
  void duplicateEntry() {
    InMemoryKeyLookup.Builder builder =
        InMemoryKeyLookup.builder().add(ISSUER, KID, signer().p256PublicKey());
    assertThatThrownBy(() -> builder.add(ISSUER, KID, signer(2).p256PublicKey()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§8.1 / §8.2 AC-24: a key not on P-256 is rejected when the lookup is built")
  void invalidKeysRejectedAtBuildTime() throws Exception {
    KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
    g.initialize(new ECGenParameterSpec("secp384r1"));
    ECPublicKey p384 = (ECPublicKey) g.generateKeyPair().getPublic();
    assertThatThrownBy(() -> InMemoryKeyLookup.builder().add(ISSUER, KID, p384))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("P-256");
    String yPlusOne = b64(P256.fixed(new BigInteger(1, unb64(Y1)).add(BigInteger.ONE)));
    assertThatThrownBy(() -> P256PublicKey.fromCoordinates(X1, yPlusOne))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("not on the P-256 curve");
    assertThatThrownBy(() -> P256PublicKey.fromCoordinates(X1, "AAAA"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> P256PublicKey.fromCoordinates(X1 + "=", Y1))
        .isInstanceOf(IllegalArgumentException.class);
    String p = b64(P256.fixed(P256.P));
    assertThatThrownBy(() -> P256PublicKey.fromCoordinates(p, p))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§8.2 AC-24: P256PublicKey converts between JWK, JDK key and coordinates")
  void conversions() {
    P256PublicKey key = P256PublicKey.fromCoordinates(X1, Y1);
    assertThat(key.x()).isEqualTo(X1);
    assertThat(key.y()).isEqualTo(Y1);
    assertThat(P256PublicKey.of(key.toEcPublicKey())).isEqualTo(key).hasSameHashCodeAs(key);
    assertThat(P256PublicKey.of(key.toJwk())).isEqualTo(key);
    assertThat(key.toJwk().x()).isEqualTo(X1);
    assertThat(key).isNotEqualTo(signer(2).p256PublicKey()).isNotEqualTo("x");
    assertThat(key.toString()).contains(X1).contains(Y1);
  }
}
