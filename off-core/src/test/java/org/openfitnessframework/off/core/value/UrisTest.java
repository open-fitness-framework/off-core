package org.openfitnessframework.off.core.value;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonString;

class UrisTest {

  @ParameterizedTest(name = "§4.1 AC-17: absolute URI {0} is accepted")
  @ValueSource(
      strings = {
        "https://validator.example/issuer#key-1",
        "https://validator.example",
        "https://validator.example:8443/a/b?x=1&y=%20#",
        "http://user:pw@host.example/",
        "urn:example:fitness:1",
        "mailto:someone@example.org",
        "tag:example.org,2026:x",
        "a:",
        "a+b-c.d:/path",
        "file:///etc/x",
        "https://[2001:db8::1]/x",
        "https://[2001:db8::1]:443/x",
        "https://[::]/",
        "https://[::1]",
        "https://[1:2:3:4:5:6:7:8]/",
        "https://[1:2:3:4:5:6:1.2.3.4]/",
        "https://[::ffff:192.168.0.1]/",
        "https://[fe80::]/",
        "https://[v1.fe80::a+en1]/",
        "https://[V7.x:y]/",
        "https://192.168.0.1:/",
        "https://h/%7Euser/~a!$&'()*+,;=:@/x?/?#/?",
        "http://%41%42/"
      })
  void absolute(String uri) {
    assertThat(Uris.checkAbsolute(uri, "/u").value()).isEqualTo(uri);
    assertThat(Uris.checkAbsolute(new JsonString(uri), "/u").value()).isEqualTo(uri);
    assertThat(Uris.isAbsolute(uri)).isTrue();
  }

  @ParameterizedTest(name = "§4.1 AC-17: \"{0}\" is rejected with INVALID_URI")
  @ValueSource(
      strings = {
        "",
        "/path",
        "//host/x",
        "#frag",
        "relative/path",
        ":no-scheme",
        "1http://x",
        "ht_tp://x",
        "https://exa mple.org",
        " https://example.org",
        "https://example.org/ä",
        "https://example.org/%",
        "https://example.org/%2",
        "https://example.org/%zz",
        "https://example.org/a%2g",
        "https://example.org/a|b",
        "https://example.org/?a^b",
        "https://example.org/#a#b",
        "https://example.org/\\",
        "https://exa<mple.org",
        "https://us[er@host/",
        "https://host:80a/",
        "https://[2001:db8::1/",
        "https://[2001:db8::1]x/",
        "https://[2001:db8:::1]/",
        "https://[1::2::3]/",
        "https://[1:2:3:4:5:6:7]/",
        "https://[1:2:3:4:5:6:7:8:9]/",
        "https://[1:2:3:4:5:6:7::8]/",
        "https://[12345::]/",
        "https://[g::]/",
        "https://[1.2.3.4::]/",
        "https://[::1.2.3]/",
        "https://[::1.2.3.256]/",
        "https://[::1.2.3.04]/",
        "https://[::1.2.3.a]/",
        "https://[::1.2..3]/",
        "https://[::1234.2.3.4]/",
        "https://[1:]/",
        "https://[]/",
        "https://[v.x]/",
        "https://[vg.x]/",
        "https://[v1.]/",
        "https://[v1.x/y]/",
        "https://[v1]/",
        "https://h@[::1]x/",
        "https://a@b@c/",
        "tab:\tx"
      })
  void notAbsolute(String uri) {
    Violation v = Uris.checkAbsolute(uri, "/u").violations().get(0);
    assertThat(v.code()).isEqualTo(ViolationCode.INVALID_URI);
    assertThat(v.pointer()).isEqualTo("/u");
    assertThat(Uris.isAbsolute(uri)).isFalse();
  }

  @Test
  @DisplayName("§4.1 AC-17: a non-string is not a URI")
  void nonString() {
    assertThat(Uris.checkAbsolute(new JsonNumber("1"), "/u").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_URI);
    assertThat(Uris.checkHttps(new JsonNumber("1"), "/u").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_URI);
  }

  @Test
  @DisplayName("§4.1 AC-18: URIs are compared exactly, without normalization")
  void noNormalization() {
    String[][] pairs = {
      {"https://example.org/a", "HTTPS://example.org/a"},
      {"https://example.org/a", "https://EXAMPLE.org/a"},
      {"https://example.org/~a", "https://example.org/%7Ea"},
      {"https://example.org/%7ea", "https://example.org/%7Ea"},
      {"https://example.org/a", "https://example.org/a/"},
      {"https://example.org", "https://example.org/"}
    };
    for (String[] pair : pairs) {
      String a = Uris.checkAbsolute(pair[0], "").value();
      String b = Uris.checkAbsolute(pair[1], "").value();
      assertThat(a).isEqualTo(pair[0]).isNotEqualTo(b);
    }
  }

  @ParameterizedTest(name = "§4.1 AC-19: HTTPS URI {0} is accepted")
  @ValueSource(
      strings = {
        "https://validator.example/issuer#key-1",
        "https://validator.example:8443",
        "https://[2001:db8::1]/x",
        "https://h?q"
      })
  void https(String uri) {
    assertThat(Uris.checkHttps(uri, "/u").value()).isEqualTo(uri);
    assertThat(Uris.checkHttps(new JsonString(uri), "/u").value()).isEqualTo(uri);
  }

  @ParameterizedTest(name = "§4.1 AC-19: \"{0}\" is rejected with HTTPS_REQUIRED")
  @ValueSource(
      strings = {
        "http://validator.example/",
        "HTTPS://validator.example/",
        "Https://validator.example/",
        "https:/validator.example/",
        "https:validator.example",
        "https:///path",
        "https://:443/",
        "https://user@validator.example/",
        "https://user:pw@validator.example/",
        "https://@validator.example/",
        "urn:example:x"
      })
  void httpsRequired(String uri) {
    Violation v = Uris.checkHttps(uri, "/u").violations().get(0);
    assertThat(v.code()).isEqualTo(ViolationCode.HTTPS_REQUIRED);
    assertThat(v.pointer()).isEqualTo("/u");
  }

  @Test
  @DisplayName("§4.1 AC-19: a value that is not an absolute URI gets INVALID_URI only")
  void httpsOfRelative() {
    assertThat(Uris.checkHttps("//validator.example/", "/u").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_URI);
  }

  @Test
  @DisplayName("§4.1 EC-5: the empty string is not a URI")
  void empty() {
    assertThat(Uris.checkAbsolute("", "/u").violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_URI);
  }
}
