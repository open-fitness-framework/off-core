package org.openfitnessframework.off.core.examples;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HexFormat;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.DynamicContainer;
import org.junit.jupiter.api.DynamicNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;

/** Report JWS generated with RFC 6979 and checked against the pinned digests (AC-5, AC-6). */
class GeneratedReportsTest {

  @Test
  @DisplayName("AC-5: the signer reproduces RFC 6979 A.2.5 (P-256, SHA-256, \"sample\")")
  void rfc6979Vector() {
    BigInteger d =
        new BigInteger("C9AFA9D845BA75166B5C215767B1D6934E50C3DB36E89B127B8A622B120F6721", 16);
    byte[] signature = Rfc6979.sign(d, "sample".getBytes(StandardCharsets.US_ASCII));
    assertThat(HexFormat.of().withUpperCase().formatHex(signature))
        .isEqualTo(
            "EFD48B2AACB6A8FD1140DD9CD45E81D69D2C877B56AAF991C34D0EA84EAF3716"
                + "F7CB1C942D657C41D436C7A1B6E29F65F3E900DBB9AFF4064DC4AB2F843ACDA8");
  }

  @TestFactory
  @DisplayName("AC-5 / AC-6: each report JWS is generated from its credential and matches its pin")
  Stream<DynamicNode> generated() {
    return SpecExamples.all().stream()
        .map(example ->
            DynamicContainer.dynamicContainer(
                SpecExamples.label(example.name()),
                example.reports().stream()
                    .map(report ->
                        dynamicTest(
                            report.output(),
                            () -> {
                              byte[] jws = example.jws(report);
                              assertThat(Digests.sha256(jws).value())
                                  .isEqualTo(example.indexEntry(report.output()).digest());
                              String[] parts =
                                  new String(jws, StandardCharsets.US_ASCII).split("\\.");
                              assertThat(parts).hasSize(3);
                              assertThat(decode(parts[0]))
                                  .isEqualTo(
                                      "{\"alg\":\"ES256\",\"cty\":\"vc\",\"kid\":\""
                                          + report.kid()
                                          + "\",\"typ\":\"vc+jwt\"}");
                              assertThat(decode(parts[1]))
                                  .isEqualTo(
                                      new String(
                                          Jcs.write(example.tree(report.credentialOutput()))
                                              .value(),
                                          StandardCharsets.UTF_8));
                              assertThat(Base64.getUrlDecoder().decode(parts[2])).hasSize(64);
                            }))));
  }

  @Test
  @DisplayName("AC-6: a changed credential fails with \"example <name> out of sync: <report>\"")
  void outOfSync(@TempDir Path temp) throws IOException {
    Path source = SpecExamples.root().resolve("appendix-a");
    Path copy = temp.resolve("appendix-a");
    try (Stream<Path> files = Files.walk(source)) {
      for (Path file : files.toList()) {
        Path target = copy.resolve(source.relativize(file).toString());
        if (Files.isDirectory(file)) {
          Files.createDirectories(target);
        } else {
          Files.copy(file, target);
        }
      }
    }
    Path credential = copy.resolve("report.credential.json");
    String text = Files.readString(credential, StandardCharsets.UTF_8);
    Files.writeString(credential, text.replace("2026-0042", "2026-0043"), StandardCharsets.UTF_8);

    SpecExample changed = SpecExample.load("appendix-a", copy);

    assertThatThrownBy(changed::jws)
        .isInstanceOf(AssertionError.class)
        .hasMessage("example appendix-a out of sync: report.jwt");
  }

  private static String decode(String part) {
    return new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8);
  }
}
