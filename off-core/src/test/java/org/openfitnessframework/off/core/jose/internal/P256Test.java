package org.openfitnessframework.off.core.jose.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class P256Test {

  @Test
  @DisplayName("§8.1 AC-9: d·G agrees with the JDK for generated keys and for d = 1, 2, n−1")
  void multiplyGenerator() throws Exception {
    KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
    g.initialize(new ECGenParameterSpec("secp256r1"));
    for (int i = 0; i < 5; i++) {
      var pair = g.generateKeyPair();
      BigInteger d = ((ECPrivateKey) pair.getPrivate()).getS();
      ECPublicKey pub = (ECPublicKey) pair.getPublic();
      BigInteger[] q = P256.multiplyGenerator(d);
      assertThat(q[0]).isEqualTo(pub.getW().getAffineX());
      assertThat(q[1]).isEqualTo(pub.getW().getAffineY());
    }
    BigInteger[] g1 = P256.multiplyGenerator(BigInteger.ONE);
    assertThat(P256.onCurve(g1[0], g1[1])).isTrue();
    BigInteger[] g2 = P256.multiplyGenerator(BigInteger.TWO);
    assertThat(P256.onCurve(g2[0], g2[1])).isTrue();
    BigInteger[] minus = P256.multiplyGenerator(P256.N.subtract(BigInteger.ONE));
    assertThat(minus[0]).isEqualTo(g1[0]);
    assertThat(minus[1]).isEqualTo(P256.P.subtract(g1[1]));
    assertThatThrownBy(() -> P256.multiplyGenerator(BigInteger.ZERO))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> P256.multiplyGenerator(P256.N))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§8.2 AC-24: the curve check rejects negative and out-of-field coordinates")
  void onCurve() {
    BigInteger[] g = P256.multiplyGenerator(BigInteger.ONE);
    assertThat(P256.onCurve(g[0].negate(), g[1])).isFalse();
    assertThat(P256.onCurve(g[0], g[1].negate())).isFalse();
    assertThat(P256.onCurve(g[0].add(P256.P), g[1])).isFalse();
    assertThat(P256.onCurve(g[0], g[1].add(P256.P))).isFalse();
    assertThat(P256.onCurve(g[0], g[1].add(BigInteger.ONE))).isFalse();
  }

  @Test
  @DisplayName("§8.1 AC-18: the range check needs 64 bytes and R, S in 1 … n−1")
  void inRange() {
    byte[] ok = new byte[64];
    ok[31] = 1;
    ok[63] = 1;
    assertThat(P256.inRange(ok)).isTrue();
    assertThat(P256.inRange(new byte[64])).isFalse();
    assertThat(P256.inRange(new byte[63])).isFalse();
    byte[] rZero = ok.clone();
    rZero[31] = 0;
    assertThat(P256.inRange(rZero)).isFalse();
    byte[] sZero = ok.clone();
    sZero[63] = 0;
    assertThat(P256.inRange(sZero)).isFalse();
    assertThat(
            P256.verify(
                P256.publicKey(
                    P256.multiplyGenerator(BigInteger.ONE)[0],
                    P256.multiplyGenerator(BigInteger.ONE)[1]),
                new byte[0],
                new byte[64]))
        .isFalse();
  }

  @Test
  @DisplayName("§8.1 AC-7: fixed writes 32 bytes, padded or trimmed of the sign byte")
  void fixed() {
    assertThat(P256.fixed(BigInteger.ONE)).hasSize(32).endsWith((byte) 1);
    assertThat(P256.fixed(P256.N)).hasSize(32).startsWith((byte) 0xff);
  }

  @Test
  @DisplayName("§8.2 AC-24: P-384 parameters are not P-256")
  void otherCurve() throws Exception {
    KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
    g.initialize(new ECGenParameterSpec("secp384r1"));
    assertThat(P256.isP256(((ECPublicKey) g.generateKeyPair().getPublic()).getParams())).isFalse();
    assertThat(P256.isP256(P256.PARAMETERS)).isTrue();
  }
}
