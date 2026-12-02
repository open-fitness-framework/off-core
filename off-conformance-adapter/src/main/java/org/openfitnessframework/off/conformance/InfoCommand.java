package org.openfitnessframework.off.conformance;

import java.util.List;
import org.openfitnessframework.off.core.OffCore;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/** {@code info}: what this adapter implements (AC-19). */
final class InfoCommand {

  /** The conformance classes of the off-conformance briefing (§4.1) the adapter implements. */
  static final List<String> CLASSES =
      List.of("core-evaluator", "core-verifier", "core-validator", "core-issuer");

  /**
   * The version of the off-conformance adapter protocol this adapter implements (AC-19, #74):
   * version 1 is the reading of off-conformance#3 plus {@code protocolVersion} in {@code info}.
   */
  static final int PROTOCOL_VERSION = 1;

  private InfoCommand() {}

  static JsonValue info() {
    return Results.object(
        "name", new JsonString("off-core"),
        "version", new JsonString(AdapterVersion.VERSION),
        "specVersion", new JsonString(OffCore.SPEC_VERSION),
        "protocolVersion", new JsonNumber(Integer.toString(PROTOCOL_VERSION)),
        "classes", Results.strings(CLASSES),
        "supportedDefinitions", new JsonArray(List.of(HeightCompletenessPlugin.REF.toJson())),
        "genericSupport", new JsonString("case-declared"),
        "extensions", Results.strings(OffCore.supportedExtensions()));
  }
}
