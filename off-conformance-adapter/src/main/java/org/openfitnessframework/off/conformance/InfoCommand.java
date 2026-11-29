package org.openfitnessframework.off.conformance;

import java.util.List;
import org.openfitnessframework.off.core.OffCore;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/** {@code info}: what this adapter implements (AC-19). */
final class InfoCommand {

  /** The conformance classes of the off-conformance briefing (§4.1) the adapter implements. */
  static final List<String> CLASSES =
      List.of("core-evaluator", "core-verifier", "core-validator", "core-issuer");

  private InfoCommand() {}

  static JsonValue info() {
    return Results.object(
        "name", new JsonString("off-core"),
        "version", new JsonString(AdapterVersion.VERSION),
        "specVersion", new JsonString(OffCore.SPEC_VERSION),
        "classes", Results.strings(CLASSES),
        "supportedDefinitions", new JsonArray(List.of(HeightCompletenessPlugin.REF.toJson())),
        "genericSupport", new JsonString("case-declared"),
        "extensions", Results.strings(OffCore.supportedExtensions()));
  }
}
