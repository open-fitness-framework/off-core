package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.a2Body;
import static org.openfitnessframework.off.core.model.Fixtures.codes;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

class EvidenceItemTest {

  private static JsonValue item() {
    return Fixtures.get(a2Body(), "/evidence/0");
  }

  private static void assertItem(JsonValue item, String... expected) {
    assertThat(codes(EvidenceItem.read(item))).containsExactly(expected);
  }

  @Test
  @DisplayName("§6.4 AC-33: the A.2 evidence item is valid; description round-trips")
  void valid() {
    assertItem(item());
    JsonValue described = with(item(), "/description", "\"Validator log\"");
    EvidenceItem e = EvidenceItem.read(described).value();
    assertThat(e.description()).isEqualTo("Validator log");
    assertThat(e.role()).isEqualTo(EvidenceRole.LOG);
    assertThat(e.toJson()).isEqualTo(described);
  }

  @Test
  @DisplayName("§6.4 AC-7 AC-33: required members and formats of an evidence item")
  void members() {
    for (String name : List.of("id", "resource", "href", "mediaType", "role")) {
      assertItem(without(item(), "/" + name), v(MISSING_MEMBER, ""));
    }
    assertItem(with(item(), "/id", "\"_log\""), v(INVALID_LOCAL_ID, "/id"));
    assertItem(
        with(item(), "/href", "\"http://validator.example/log\""), v(HTTPS_REQUIRED, "/href"));
    assertItem(with(item(), "/href", "\"https://validator.example/log#l1\""));
    assertItem(with(item(), "/description", "null"), v(WRONG_JSON_TYPE, "/description"));
    assertItem(with(item(), "/mediaType", "1"), v(WRONG_JSON_TYPE, "/mediaType"));
    assertItem(with(item(), "/size", "1"), v(UNKNOWN_MEMBER, "/size"));
    assertItem(
        with(item(), "/resource/digest", "{}"),
        v(MISSING_MEMBER, "/resource/digest"),
        v(MISSING_MEMBER, "/resource/digest"));
  }

  @ParameterizedTest(name = "§6.4 AC-10: role {0} is valid")
  @ValueSource(strings = {"log", "result", "reference", "method", "other"})
  void roles(String role) {
    assertItem(with(item(), "/role", "\"" + role + "\""));
  }

  @ParameterizedTest(name = "§6.4 AC-10: role {0} is INVALID_ENUM_VALUE")
  @ValueSource(strings = {"Log", "logs", ""})
  void invalidRoles(String role) {
    assertItem(with(item(), "/role", "\"" + role + "\""), v(INVALID_ENUM_VALUE, "/role"));
  }

  @ParameterizedTest(name = "§6.4 AC-33: mediaType \"{0}\" is valid")
  @ValueSource(
      strings = {
        "application/json",
        "text/plain; charset=utf-8",
        "text/plain;charset=\"utf-8\"",
        "application/vnd.ogc.gpkg+sqlite3",
        "image/tiff; application=geotiff; profile=cloud-optimized",
        "x-custom/x.y_z-1",
        "text/plain;",
        "text/plain ; a=\"q\\\"x\"",
        "Text/HTML"
      })
  void validMediaTypes(String mediaType) {
    assertItem(with(item(), "/mediaType", new JsonString(mediaType)));
  }

  @ParameterizedTest(name = "§6.4 AC-33: mediaType \"{0}\" is INVALID_MEDIA_TYPE")
  @ValueSource(
      strings = {
        "",
        "json",
        "application/",
        "/json",
        "application/json/x",
        "application /json",
        "application/json charset=utf-8",
        "text/plain; charset",
        "text/plain; charset=",
        "text/plain; charset=\"utf-8",
        "text/plain; =utf-8",
        "text/plain; charset=utf 8",
        "*/*",
        ".text/plain",
        "text/pläin",
        "text/plain; a=\"ä\"",
        "text/plain; a=\"\\\u0001\""
      })
  void invalidMediaTypes(String mediaType) {
    assertItem(
        with(item(), "/mediaType", new JsonString(mediaType)), v(INVALID_MEDIA_TYPE, "/mediaType"));
  }

  @Test
  @DisplayName("§6.4 AC-33: type and subtype names have at most 127 characters")
  void mediaTypeLength() {
    String name127 = "a".repeat(127);
    assertItem(with(item(), "/mediaType", new JsonString("application/" + name127)));
    assertItem(
        with(item(), "/mediaType", new JsonString("application/" + name127 + "a")),
        v(INVALID_MEDIA_TYPE, "/mediaType"));
  }

  @Test
  @DisplayName("§6.4 AC-3: the evidence item builder runs the reading checks")
  void builder() {
    EvidenceItem e = EvidenceItem.read(item()).value();
    EvidenceItem.Builder b =
        EvidenceItem.builder()
            .id(e.id())
            .resource(e.resource())
            .href(e.href())
            .mediaType(e.mediaType())
            .role(e.role());
    assertThat(b.build().value()).isEqualTo(e);
    assertThat(codes(b.mediaType("json").role(null).build()))
        .containsExactly(v(MISSING_MEMBER, ""), v(INVALID_MEDIA_TYPE, "/mediaType"));
  }
}
