package org.openfitnessframework.off.core.resolve;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Digest;

class VerifiedResolutionTest {

  static final String ID = "https://example.org/artifact";
  static final byte[] BYTES = "{\"a\":1}".getBytes(StandardCharsets.UTF_8);
  static final ArtifactRef REF = new ArtifactRef(ID, Digests.sha256(BYTES));

  static ArtifactResolver serving(byte[] bytes) {
    return ref -> ArtifactResolver.Lookup.found(new ByteArrayInputStream(bytes));
  }

  static ArtifactResolver missing(String reason) {
    return ref -> ArtifactResolver.Lookup.missing(reason);
  }

  @Test
  @DisplayName("§4.3 AC-12 / AC-13: matching bytes give Verified with exactly those bytes")
  void verified() {
    Resolution r = VerifiedResolution.of(serving(BYTES)).resolve(REF);
    assertThat(r).isInstanceOf(Resolution.Verified.class);
    assertThat(r.isVerified()).isTrue();
    Resolution.Verified v = (Resolution.Verified) r;
    assertThat(v.ref()).isEqualTo(REF);
    assertThat(v.bytes()).isEqualTo(BYTES);
    assertThat(v.length()).isEqualTo(BYTES.length);
    assertThat(v.inputStream()).hasBinaryContent(BYTES);
    v.bytes()[0] = 'X';
    assertThat(v.bytes()).isEqualTo(BYTES);
    assertThat(v).isEqualTo(VerifiedResolution.of(serving(BYTES)).resolve(REF));
    assertThat(v.hashCode())
        .isEqualTo(VerifiedResolution.of(serving(BYTES)).resolve(REF).hashCode());
    assertThat(v).isNotEqualTo("x");
    assertThat(v.toString()).contains(ID);
  }

  @Test
  @DisplayName("§4.3 AC-13: other bytes give DIGEST_MISMATCH, never the bytes")
  void mismatch() {
    Resolution r = VerifiedResolution.of(serving(new byte[] {1})).resolve(REF);
    assertThat(r).isInstanceOf(Resolution.DigestMismatch.class);
    assertThat(r.isVerified()).isFalse();
    Resolution.DigestMismatch m = (Resolution.DigestMismatch) r;
    assertThat(m.code()).isEqualTo(ViolationCode.DIGEST_MISMATCH);
    assertThat(m.actual()).isEqualTo(Digests.sha256(new byte[] {1}));
    assertThat(m.message()).contains(REF.digest().value()).contains(m.actual().value());
    assertThat(m.ref()).isEqualTo(REF);
  }

  @Test
  @DisplayName("§4.3 AC-13: not found anywhere gives NOT_FOUND with all reasons")
  void notFound() {
    Resolution r = VerifiedResolution.of(missing("first"), missing("second")).resolve(REF);
    assertThat(r).isInstanceOf(Resolution.NotFound.class);
    assertThat(((Resolution.NotFound) r).message()).contains("first").contains("second");
    assertThat(r.ref()).isEqualTo(REF);
  }

  @Test
  @DisplayName("§4.3 EC-5: zero bytes for the empty-input digest are verified")
  void emptyBytes() {
    ArtifactRef empty = new ArtifactRef(ID, Digests.sha256(new byte[0]));
    Resolution r = VerifiedResolution.of(serving(new byte[0])).resolve(empty);
    assertThat(r.isVerified()).isTrue();
    assertThat(((Resolution.Verified) r).length()).isZero();
  }

  @Test
  @DisplayName("§4.3 AC-14 / EC-11: exactly 16 MiB is accepted, 16 MiB + 1 is RESOURCE_LIMIT")
  void defaultLimit() {
    assertThat(VerifiedResolution.DEFAULT_MAX_BYTES).isEqualTo(16 * 1024 * 1024);
    byte[] exact = new byte[16 * 1024 * 1024];
    ArtifactRef exactRef = new ArtifactRef(ID, Digests.sha256(exact));
    VerifiedResolution resolution = VerifiedResolution.of(serving(exact));
    assertThat(resolution.maxBytes()).isEqualTo(VerifiedResolution.DEFAULT_MAX_BYTES);
    assertThat(resolution.resolve(exactRef).isVerified()).isTrue();

    byte[] over = new byte[16 * 1024 * 1024 + 1];
    ArtifactRef overRef = new ArtifactRef(ID, Digests.sha256(over));
    Resolution r = VerifiedResolution.of(serving(over)).resolve(overRef);
    assertThat(r).isInstanceOf(Resolution.ResourceLimit.class);
    Resolution.ResourceLimit limit = (Resolution.ResourceLimit) r;
    assertThat(limit.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
    assertThat(limit.maxBytes()).isEqualTo(VerifiedResolution.DEFAULT_MAX_BYTES);
    assertThat(limit.ref()).isEqualTo(overRef);
  }

  @Test
  @DisplayName("§4.3 AC-14: configurable limit; reading stops at the limit")
  void configuredLimitStopsReading() {
    AtomicLong read = new AtomicLong();
    AtomicBoolean closed = new AtomicBoolean();
    InputStream endless =
        new InputStream() {
          @Override
          public int read() {
            read.incrementAndGet();
            return 0;
          }

          @Override
          public int read(byte[] b, int off, int len) {
            read.addAndGet(len);
            java.util.Arrays.fill(b, off, off + len, (byte) 0);
            return len;
          }

          @Override
          public void close() {
            closed.set(true);
          }
        };
    Resolution r =
        VerifiedResolution.of(ref -> ArtifactResolver.Lookup.found(endless))
            .withMaxBytes(100)
            .resolve(REF);
    assertThat(r).isInstanceOf(Resolution.ResourceLimit.class);
    assertThat(read.get()).isLessThanOrEqualTo(101);
    assertThat(closed).isTrue();

    VerifiedResolution exact = VerifiedResolution.of(serving(BYTES)).withMaxBytes(BYTES.length);
    assertThat(exact.resolve(REF).isVerified()).isTrue();
    assertThat(exact.withMaxBytes(BYTES.length - 1).resolve(REF))
        .isInstanceOf(Resolution.ResourceLimit.class);
    assertThat(
            VerifiedResolution.of(serving(new byte[0]))
                .withMaxBytes(0)
                .resolve(new ArtifactRef(ID, Digests.sha256(new byte[0])))
                .isVerified())
        .isTrue();
  }

  @Test
  @DisplayName("§4.3 AC-14: the limit must be 0 … MAX_LIMIT")
  void limitRange() {
    VerifiedResolution r = VerifiedResolution.of(serving(BYTES));
    assertThatThrownBy(() -> r.withMaxBytes(-1)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> r.withMaxBytes(Integer.MAX_VALUE))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(r.withMaxBytes(VerifiedResolution.MAX_LIMIT).maxBytes())
        .isEqualTo(VerifiedResolution.MAX_LIMIT);
  }

  @Test
  @DisplayName("§4.3 AC-15: resolvers are asked in order; the first that finds it decides")
  void chainOrder() {
    List<String> asked = new ArrayList<>();
    ArtifactResolver a =
        ref -> {
          asked.add("a");
          return ArtifactResolver.Lookup.missing("a");
        };
    ArtifactResolver b =
        ref -> {
          asked.add("b");
          return ArtifactResolver.Lookup.found(new ByteArrayInputStream(BYTES));
        };
    ArtifactResolver c =
        ref -> {
          asked.add("c");
          return ArtifactResolver.Lookup.found(new ByteArrayInputStream(BYTES));
        };
    assertThat(VerifiedResolution.of(List.of(a, b, c)).resolve(REF).isVerified()).isTrue();
    assertThat(asked).containsExactly("a", "b");
  }

  @Test
  @DisplayName("§4.3 AC-15 / EC-10: tampered bytes in the first resolver are final")
  void tamperedFirst() {
    AtomicInteger secondAsked = new AtomicInteger();
    ArtifactResolver second =
        ref -> {
          secondAsked.incrementAndGet();
          return ArtifactResolver.Lookup.found(new ByteArrayInputStream(BYTES));
        };
    Resolution r = VerifiedResolution.of(serving(new byte[] {9}), second).resolve(REF);
    assertThat(r).isInstanceOf(Resolution.DigestMismatch.class);
    assertThat(secondAsked).hasValue(0);

    byte[] big = new byte[11];
    Resolution limit = VerifiedResolution.of(serving(big), second).withMaxBytes(10).resolve(REF);
    assertThat(limit).isInstanceOf(Resolution.ResourceLimit.class);
    assertThat(secondAsked).hasValue(0);
  }

  @Test
  @DisplayName("§4.3 AC-15: an I/O error of a resolver propagates")
  void ioErrorPropagates() {
    OffException failure = new OffException("boom", new IOException("disk"));
    ArtifactResolver failing =
        ref -> {
          throw failure;
        };
    assertThatThrownBy(() -> VerifiedResolution.of(missing("x"), failing).resolve(REF))
        .isSameAs(failure);
  }

  @Test
  @DisplayName("§4.3 AC-12: an I/O error while reading the stream is an OffException")
  void readErrorIsOffException() {
    InputStream broken =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("broken");
          }

          @Override
          public int read(byte[] b, int off, int len) throws IOException {
            throw new IOException("broken");
          }
        };
    assertThatThrownBy(
            () -> VerifiedResolution.of(ref -> ArtifactResolver.Lookup.found(broken)).resolve(REF))
        .isInstanceOf(OffException.class)
        .hasMessageContaining(ID)
        .hasCauseInstanceOf(IOException.class);
  }

  @Test
  @DisplayName("§4.3 AC-12: programming errors are reported clearly")
  @SuppressWarnings("NullAway")
  void programmingErrors() {
    assertThatThrownBy(() -> VerifiedResolution.of(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> VerifiedResolution.of(ref -> null).resolve(REF))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ArtifactResolver.Lookup.missing(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> ArtifactResolver.Lookup.found(null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("§4.3 AC-16: safe to use from several threads at once")
  void threads() throws Exception {
    byte[] other = "other".getBytes(StandardCharsets.UTF_8);
    InMemoryResolver memory = InMemoryResolver.builder().add(ID, BYTES).add(ID, other).build();
    VerifiedResolution resolution = VerifiedResolution.of(memory);
    ArtifactRef otherRef = new ArtifactRef(ID, Digests.sha256(other));
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Boolean>> results = new ArrayList<>();
      for (int i = 0; i < 400; i++) {
        boolean even = i % 2 == 0;
        results.add(
            pool.submit(() -> {
              Resolution r = resolution.resolve(even ? REF : otherRef);
              return r instanceof Resolution.Verified v
                  && java.util.Arrays.equals(v.bytes(), even ? BYTES : other);
            }));
      }
      for (Future<Boolean> f : results) {
        assertThat(f.get()).isTrue();
      }
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  @DisplayName("§4.3 AC-13: digest of the reference is compared, not the id")
  void idIrrelevantForDigest() {
    ArtifactRef otherId = new ArtifactRef("urn:other", new Digest("sha-256", REF.digest().value()));
    assertThat(VerifiedResolution.of(serving(BYTES)).resolve(otherId).isVerified()).isTrue();
  }
}
