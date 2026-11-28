package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.jose.JoseFixtures.*;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.PlainHeader;
import com.nimbusds.jose.PlainObject;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.impl.ECDSA;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.util.Base64URL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Jcs;

/** Independent cross-check of signing and verification with Nimbus JOSE+JWT (test scope only). */
class NimbusCrossCheckTest {

  static ECKey nimbusKey() throws Exception {
    return ECKey.parse(jwk(1));
  }

  static JWSHeader.Builder offHeaderBuilder(JWSAlgorithm alg) {
    return new JWSHeader.Builder(alg)
        .type(new JOSEObjectType("vc+jwt"))
        .contentType("vc")
        .keyID(KID);
  }

  static byte[] nimbusSigned(byte[] payload) throws Exception {
    JWSObject jws =
        new JWSObject(offHeaderBuilder(JWSAlgorithm.ES256).build(), new Payload(payload));
    jws.sign(new ECDSASigner(nimbusKey()));
    return ascii(jws.serialize());
  }

  @Test
  @DisplayName("§8.1 AC-26: Nimbus verifies a JWS signed by off-core")
  void nimbusVerifiesOffCore() throws Exception {
    JWSObject parsed = JWSObject.parse(ascii(signedA2()));
    assertThat(parsed.verify(new ECDSAVerifier(nimbusKey().toPublicJWK()))).isTrue();
    assertThat(parsed.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.ES256);
    assertThat(parsed.getHeader().getType().getType()).isEqualTo("vc+jwt");
    assertThat(parsed.getHeader().getContentType()).isEqualTo("vc");
    assertThat(parsed.getHeader().getKeyID()).isEqualTo(KID);
    assertThat(parsed.getHeader().toJSONObject()).hasSize(4);
    assertThat(parsed.getPayload().toBytes()).isEqualTo(Jcs.write(a2()).value());
  }

  @Test
  @DisplayName("§8.1 AC-26: off-core verifies Nimbus JWS with a JCS and a non-JCS payload")
  void offCoreVerifiesNimbus() throws Exception {
    for (byte[] payload : new byte[][] {Jcs.write(a2()).value(), a2Bytes()}) {
      Validation<VerifiedReport> result = ReportVerifier.verify(nimbusSigned(payload), lookup());
      assertThat(result.isValid()).as(result.violations().toString()).isTrue();
      assertThat(result.value().payloadBytes()).isEqualTo(payload);
      assertThat(result.value().credential()).isEqualTo(a2());
    }
  }

  @Test
  @DisplayName("§8.1 AC-27: a Nimbus alg none JWS is rejected")
  void algNone() {
    PlainHeader header =
        new PlainHeader.Builder().type(new JOSEObjectType("vc+jwt")).contentType("vc").build();
    String plain = new PlainObject(header, new Payload(a2Bytes())).serialize();
    // Nimbus writes "header.payload." with an empty signature part
    assertOnly(ReportVerifier.verify(ascii(plain), lookup()), ViolationCode.MALFORMED_JWS);
    // with a signature part appended, the header (no kid) is rejected first
    assertOnly(
        ReportVerifier.verify(ascii(plain + "AAAA"), lookup()), ViolationCode.INVALID_HEADER);
  }

  @Test
  @DisplayName("§8.1 AC-27: a Nimbus HS256 JWS keyed with the public key bytes is rejected")
  void hmacWithPublicKey() throws Exception {
    byte[] secret = signer().publicKey().getEncoded();
    JWSObject jws =
        new JWSObject(
            offHeaderBuilder(JWSAlgorithm.HS256).build(), new Payload(Jcs.write(a2()).value()));
    jws.sign(new MACSigner(secret));
    ReportVerifierTest.CountingLookup lookup = new ReportVerifierTest.CountingLookup(lookup());
    assertOnly(
        ReportVerifier.verify(ascii(jws.serialize()), lookup), ViolationCode.UNSUPPORTED_ALGORITHM);
    assertThat(lookup.calls).hasValue(0);
  }

  @Test
  @DisplayName("§8.1 AC-27: a Nimbus JWS with an extra jwk header member is rejected")
  void extraHeaderMember() throws Exception {
    // the attacker embeds their own key: the wrong test key signs and is carried in the header
    ECKey attacker = ECKey.parse(jwk(2));
    JWSObject jws =
        new JWSObject(
            offHeaderBuilder(JWSAlgorithm.ES256).jwk(attacker.toPublicJWK()).build(),
            new Payload(Jcs.write(a2()).value()));
    jws.sign(new ECDSASigner(attacker));
    assertOnly(
        ReportVerifier.verify(ascii(jws.serialize()), lookup()), ViolationCode.INVALID_HEADER);
  }

  @Test
  @DisplayName("§8.1 AC-27: a Nimbus JWS with a DER signature is rejected")
  void derSignature() throws Exception {
    JWSObject jws = JWSObject.parse(ascii(nimbusSigned(Jcs.write(a2()).value())));
    byte[] der = ECDSA.transcodeSignatureToDER(jws.getSignature().decode());
    String forged =
        jws.getParsedParts()[0] + "." + jws.getParsedParts()[1] + "." + Base64URL.encode(der);
    assertOnly(ReportVerifier.verify(ascii(forged), lookup()), ViolationCode.INVALID_SIGNATURE);
  }
}
