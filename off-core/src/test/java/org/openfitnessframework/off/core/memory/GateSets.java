package org.openfitnessframework.off.core.memory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.DefinitionPlugin;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;

/**
 * The test sets of the memory gate (PROJ-18, "Test sets") and of the measurement run (PROJ-20,
 * "Test sets"), generated at test time (PROJ-18 AC-15, PROJ-20 AC-4): a fresh P-256 key, 10 test
 * definitions with a plug-in that reads every value of a record's {@code details}, a profile with
 * one requirement per definition, a policy that trusts the key's issuer for all of them, 16 report
 * JWS of the same size and the request.
 *
 * <p>The files are written into a folder: {@code profile.json}, {@code policy.json}, {@code
 * request.json} and {@code report-NN.jwt}. {@link GateMain} reads them back in a fresh JVM.
 */
final class GateSets {

  /** The record shapes. */
  enum Shape {
    /** 20 records per report, each with one large {@code details} array; every record used. */
    L,
    /** As many small records as fit; every tenth used, the others unused. */
    M
  }

  static final String PROFILE_ID = "https://profiles.example.org/gate/1.0.0.json";
  static final String POLICY_ID = "https://city.example/policies/gate.json";
  static final String REQUEST_ID = "https://city.example/evaluations/gate.json";
  static final String ISSUER = "https://validator.example/issuer";
  static final String KID = "https://validator.example/issuer#gate-key";
  static final int REPORTS = 16;
  static final int REQUIREMENTS = 10;

  /** The size of every report JWS: 16 of them plus profile and policy give 250 to 256 MiB. */
  static final int JWS_BYTES = 16_600_000;

  static final String SUBJECT =
      "{\"assetId\": \"https://data.city.example/buildings\", \"representationId\":"
          + " \"https://data.city.example/buildings/geopackage\", \"snapshotId\":"
          + " \"https://data.city.example/buildings/snapshots/2026-11-01\", \"digestKind\":"
          + " \"content\", \"digest\": {\"algorithm\": \"sha-256\", \"value\":"
          + " \"94cb6a728b545adccb461ebb4f34088002a6dd57160f4e8203c07e1f11ad0df6\"}}";

  /** The subject of every report of the set EXCLUDED: another {@code snapshotId}. */
  static final String EXCLUDED_SNAPSHOT =
      "https://data.city.example/buildings/snapshots/2026-10-01";

  private static final String UNUSED_DEFINITION =
      "{\"id\": \"https://defs.example.org/gate/unused/1.0\", \"digest\": {\"algorithm\":"
          + " \"sha-256\", \"value\":"
          + " \"0000000000000000000000000000000000000000000000000000000000000000\"}}";

  private GateSets() {}

  static String reportId(int n) {
    return String.format(Locale.ROOT, "https://store.example/gate/report-%02d.jwt", n);
  }

  static String reportFile(int n) {
    return String.format(Locale.ROOT, "report-%02d.jwt", n);
  }

  // ---------------------------------------------------------------- definitions

  /** The JCS bytes of definition i, a test definition with one string parameter {@code p}. */
  static byte[] definition(int i) {
    String text =
        "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\", \"id\":"
            + " \"https://defs.example.org/gate/d"
            + i
            + "/1.0\", \"version\": \"1.0.0\", \"kind\": \"test\", \"name\": \"Gate definition "
            + i
            + "\", \"assessedProperty\": \"A property.\", \"parameterSchema\": {\"type\":"
            + " \"object\", \"required\": [\"p\"], \"additionalProperties\": false,"
            + " \"properties\": {\"p\": {\"type\": \"string\"}}}, \"interpretation\": \"Passed if"
            + " the property holds.\", \"indeterminateCases\": []}";
    return jcs(text);
  }

  static ArtifactRef definitionRef(int i) {
    return new ArtifactRef(
        "https://defs.example.org/gate/d" + i + "/1.0", Digests.sha256(definition(i)));
  }

  private static String refJson(ArtifactRef ref) {
    return new String(Jcs.write(ref.toJson()).value(), StandardCharsets.UTF_8);
  }

  /** The supported definitions: all 10, each with the reading plug-in. */
  static SupportedDefinitions definitions() {
    List<DefinitionEntry> entries = new ArrayList<>();
    for (int i = 0; i < REQUIREMENTS; i++) {
      entries.add(
          DefinitionEntry.withPlugin(
              definitionRef(i), definition(i), new Reader(definitionRef(i))));
    }
    Validation<SupportedDefinitions> set = SupportedDefinitions.build(entries);
    if (!set.isValid()) {
      throw new IllegalStateException(set.violations().toString());
    }
    return set.value();
  }

  /** A plug-in whose {@code checkRecord} reads every value in the record's {@code details}. */
  static final class Reader implements DefinitionPlugin {
    private final ArtifactRef ref;
    private long seen;

    Reader(ArtifactRef ref) {
      this.ref = ref;
    }

    @Override
    public ArtifactRef definition() {
      return ref;
    }

    @Override
    public List<Violation> checkRecord(
        AssertionRecord record, AssertionDefinition definition, ReportContext context) {
      JsonObject details = record.details();
      if (details != null) {
        long n = read(details);
        synchronized (this) {
          seen += n;
        }
      }
      return List.of();
    }

    synchronized long seen() {
      return seen;
    }

    private static long read(JsonValue value) {
      return switch (value) {
        case JsonObject o -> {
          long n = 0;
          for (JsonValue v : o.members().values()) {
            n += read(v);
          }
          yield n;
        }
        case JsonArray a -> {
          long n = 0;
          for (JsonValue v : a.elements()) {
            n += read(v);
          }
          yield n;
        }
        default -> value.hashCode() == 0 ? 2 : 1;
      };
    }
  }

  // ---------------------------------------------------------------- generation

  /**
   * Generates a set into a folder.
   *
   * @return the total resolved bytes (profile, policy and all reports)
   */
  static long write(Shape shape, Path dir) throws IOException, GeneralSecurityException {
    return write(shape == Shape.L ? MeasurementSet.L100 : MeasurementSet.M10, dir, JWS_BYTES);
  }

  /**
   * Generates one of the seven sets of the measurement run (PROJ-20) into a folder.
   *
   * @param set the set
   * @param dir the folder
   * @param jwsBytes the size of every report JWS ({@link #JWS_BYTES} for a measurement; smaller
   *     sizes only for fast tests of the set's content)
   * @return the total resolved bytes (profile, policy and all reports)
   */
  static long write(MeasurementSet set, Path dir, int jwsBytes)
      throws IOException, GeneralSecurityException {
    KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
    generator.initialize(new ECGenParameterSpec("secp256r1"));
    SoftwareSigner signer =
        SoftwareSigner.fromPkcs8(generator.generateKeyPair().getPrivate().getEncoded());

    byte[] profile = jcs(profile());
    byte[] policy = jcs(policy(signer));
    Files.write(dir.resolve("profile.json"), profile);
    Files.write(dir.resolve("policy.json"), policy);
    long total = profile.length + (long) policy.length;

    List<String> resources = new ArrayList<>();
    for (int n = 0; n < REPORTS; n++) {
      byte[] jws = report(set, n, signer, jwsBytes);
      Files.write(dir.resolve(reportFile(n)), jws);
      total += jws.length;
      resources.add(refJson(new ArtifactRef(reportId(n), Digests.sha256(jws))));
    }
    String request =
        "{\"specVersion\": \"0.3-draft\", \"type\": \"EvaluationRequest\", \"id\":"
            + " \"https://city.example/evaluations/gate\", \"subject\": "
            + SUBJECT
            + ", \"scope\": {\"kind\": \"whole\"}, \"purpose\":"
            + " \"https://purposes.example.org/gate\", \"profile\": "
            + refJson(new ArtifactRef(PROFILE_ID, Digests.sha256(profile)))
            + ", \"trustPolicy\": "
            + refJson(new ArtifactRef(POLICY_ID, Digests.sha256(policy)))
            + ", \"evaluatedAt\": \"2026-11-28T12:00:00Z\", \"reportResources\": ["
            + String.join(", ", resources)
            + "]}";
    Files.write(dir.resolve("request.json"), jcs(request));
    return total;
  }

  private static String profile() {
    List<String> requirements = new ArrayList<>();
    for (int i = 0; i < REQUIREMENTS; i++) {
      requirements.add(
          "{\"id\": \"r"
              + i
              + "\", \"description\": \"Requirement "
              + i
              + ".\", \"statement\": {\"definition\": "
              + refJson(definitionRef(i))
              + ", \"parameters\": {\"p\": \"x\"}}, \"condition\": {\"operator\": \"eq\","
              + " \"expected\": {\"type\": \"boolean\", \"value\": true}}}");
    }
    return "{\"specVersion\": \"0.3-draft\", \"type\": \"FitnessProfile\", \"id\":"
        + " \"https://profiles.example.org/gate\", \"version\": \"1.0.0\", \"name\": \"Gate\","
        + " \"purpose\": {\"id\": \"https://purposes.example.org/gate\", \"description\":"
        + " \"Memory gate.\"}, \"requirements\": ["
        + String.join(", ", requirements)
        + "]}";
  }

  private static String policy(SoftwareSigner signer) {
    List<String> allowed = new ArrayList<>();
    for (int i = 0; i < REQUIREMENTS; i++) {
      allowed.add(refJson(definitionRef(i)));
    }
    return "{\"specVersion\": \"0.3-draft\", \"type\": \"TrustPolicy\", \"id\":"
        + " \"https://city.example/policies/gate\", \"version\": \"1\", \"trustedIssuers\":"
        + " [{\"issuer\": \""
        + ISSUER
        + "\", \"keys\": [{\"id\": \""
        + KID
        + "\", \"algorithm\": \"ES256\", \"key\": {\"kty\": \"EC\", \"crv\": \"P-256\", \"x\":"
        + " \""
        + signer.p256PublicKey().x()
        + "\", \"y\": \""
        + signer.p256PublicKey().y()
        + "\"}}], \"allowedDefinitions\": ["
        + String.join(", ", allowed)
        + "]}], \"maxAssessmentAgeSeconds\": 63072000}";
  }

  /** The payload before and after the assertions array, without whitespace. */
  private static String[] skeleton(int n, MeasurementSet set) {
    // QUARANTINED: the same id for all 16 reports, with payloads that differ in the run id
    String id = set == MeasurementSet.QUARANTINED ? "0" : String.valueOf(n);
    String run = set == MeasurementSet.QUARANTINED ? "8812-" + n : "8812";
    String subject = SUBJECT;
    String snapshot = "https://data.city.example/buildings/snapshots/2026-11-01";
    if (set == MeasurementSet.EXCLUDED) {
      subject = SUBJECT.replace(snapshot, EXCLUDED_SNAPSHOT);
      snapshot = EXCLUDED_SNAPSHOT;
    }
    String head =
        "{\"@context\":[\"https://www.w3.org/ns/credentials/v2\",{\"OffFitnessReportCredential\":"
            + "\"https://www.open-fitness-framework.org/spec/0.3/FitnessReportCredential\","
            + "\"OffAssetSnapshot\":\"https://www.open-fitness-framework.org/spec/0.3/AssetSnapshot\","
            + "\"offReport\":{\"@id\":\"https://www.open-fitness-framework.org/spec/0.3/report\","
            + "\"@type\":\"@json\"}}],\"id\":\"https://validator.example/reports/gate-"
            + id
            + "\",\"type\":[\"VerifiableCredential\",\"OffFitnessReportCredential\"],\"issuer\":\""
            + ISSUER
            + "\",\"validFrom\":\"2026-11-02T10:00:00Z\",\"validUntil\":\"2027-11-02T10:00:00Z\","
            + "\"credentialSubject\":{\"id\":\""
            + snapshot
            + "\","
            + "\"type\":\"OffAssetSnapshot\",\"offReport\":{\"specVersion\":\"0.3-draft\",\"subject\":"
            + new String(jcs(subject), StandardCharsets.UTF_8)
            + ",\"scope\":{\"kind\":\"whole\"},\"coverage\":{\"kind\":\"complete\"},"
            + "\"issuedAt\":\"2026-11-02T10:00:00Z\",\"assessment\":{\"id\":"
            + "\"https://validator.example/runs/"
            + run
            + "\",\"operator\":\"https://validator.example/issuer\","
            + "\"mode\":\"earl:automatic\",\"method\":{\"id\":"
            + "\"https://validator.example/methods/buildings-check/3\",\"digest\":{\"algorithm\":"
            + "\"sha-256\",\"value\":"
            + "\"643c23bbf25fb3f7fe72fa50325d8b05dad77e68d45f28b5df789e9009e88b6f\"}},"
            + "\"endedAt\":\"2026-11-02T09:58:12Z\",\"tools\":[{\"id\":"
            + "\"https://tools.example.org/geovalidate\",\"version\":\"4.2.1\"}]},"
            + "\"assertions\":[";
    String tail =
        "],\"evidence\":[{\"id\":\"log\",\"resource\":{\"id\":"
            + "\"https://validator.example/runs/8812/log.json\",\"digest\":{\"algorithm\":\"sha-256\","
            + "\"value\":\"d7bf8740399c712b1adb9c4edfde16a921507c34fa815f03ea9538e486039ee9\"}},"
            + "\"href\":\"https://validator.example/runs/8812/log.json\",\"mediaType\":"
            + "\"application/json\",\"role\":\"log\"}]}}}";
    return new String[] {head, tail};
  }

  /** The record (JSON text) without its {@code details}, ending before the closing brace. */
  private static String recordStart(String id, String definition, String parameters) {
    return recordStart(id, definition, parameters, "");
  }

  private static String recordStart(
      String id, String definition, String parameters, String limitations) {
    return "{\"id\":\""
        + id
        + "\",\"kind\":\"test\",\"definition\":"
        + definition
        + ",\"parameters\":"
        + parameters
        + ",\"result\":{\"outcome\":\"earl:passed\"},\"evidence\":[\"log\"],\"limitations\":["
        + limitations
        + "]";
  }

  private static final String HEADER =
      b64(
          ("{\"alg\":\"ES256\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"vc+jwt\"}")
              .getBytes(StandardCharsets.UTF_8));

  /** The payload bytes that give a JWS of exactly {@link #JWS_BYTES} (signature: 86 chars). */
  static int payloadBytes() {
    return payloadBytes(JWS_BYTES);
  }

  private static int payloadBytes(int jwsBytes) {
    int payloadChars = jwsBytes - HEADER.length() - 2 - 86;
    return payloadChars / 4 * 3;
  }

  /** One report JWS of a shape (the gate sets L100 and M10). */
  static byte[] report(Shape shape, int n, SoftwareSigner signer) {
    return report(
        shape == Shape.L ? MeasurementSet.L100 : MeasurementSet.M10, n, signer, JWS_BYTES);
  }

  /** One report JWS of a set, of the given size. */
  static byte[] report(MeasurementSet set, int n, SoftwareSigner signer, int jwsBytes) {
    // DUPLICATES: one payload signed 16 times (ES256 signatures differ, so the JWS differ)
    int payloadOf = set == MeasurementSet.DUPLICATES ? 0 : n;
    String[] skeleton = skeleton(payloadOf, set);
    int target = payloadBytes(jwsBytes);
    StringBuilder b = new StringBuilder(target + 1024);
    b.append(skeleton[0]);
    int budget = target - skeleton[0].length() - skeleton[1].length();
    switch (set.shape()) {
      case L -> appendLarge(b, budget, set.usedEvery(), payloadOf);
      case M -> appendMany(b, budget, set.usedEvery());
    }
    b.append(skeleton[1]);
    // pad with insignificant whitespace before the closing brace to reach the exact size
    b.insert(b.length() - 1, " ".repeat(target - b.length()));
    byte[] payload = b.toString().getBytes(StandardCharsets.UTF_8);
    String input = HEADER + "." + b64(payload);
    byte[] signature = signer.sign(input.getBytes(StandardCharsets.US_ASCII));
    return (input + "." + b64(signature)).getBytes(StandardCharsets.US_ASCII);
  }

  /**
   * L: 20 records, each with one array of small objects. Every {@code usedEvery}-th record is used
   * (L100: all, two per requirement); the used records of all reports are spread evenly across the
   * requirements, the others name a definition no requirement names.
   */
  private static void appendLarge(StringBuilder b, int budget, int usedEvery, int n) {
    int records = 20;
    int usedPerReport = (records + usedEvery - 1) / usedEvery;
    String parameters = "{\"p\":\"x\"}";
    String unused = new String(jcs(UNUSED_DEFINITION), StandardCharsets.UTF_8);
    List<String> starts = new ArrayList<>();
    int fixed = records - 1; // commas between records
    for (int r = 0; r < records; r++) {
      String definition =
          r % usedEvery == 0
              ? refJson(definitionRef((n * usedPerReport + r / usedEvery) % REQUIREMENTS))
              : unused;
      String start = recordStart("r" + r, definition, parameters);
      starts.add(start);
      fixed += start.length() + ",\"details\":{\"items\":[]}}".length();
    }
    int perRecord = (budget - fixed) / records;
    int counter = 0;
    for (int r = 0; r < records; r++) {
      if (r > 0) {
        b.append(',');
      }
      b.append(starts.get(r)).append(",\"details\":{\"items\":[");
      int written = 0;
      boolean first = true;
      while (true) {
        String item =
            "{\"n\":" + counter + ",\"s\":\"value-" + counter + "-abcdefghijklmnopqrstuvwxyz\"}";
        int add = item.length() + (first ? 0 : 1);
        if (written + add > perRecord) {
          break;
        }
        if (!first) {
          b.append(',');
        }
        b.append(item);
        written += add;
        first = false;
        counter++;
      }
      b.append("]}}");
    }
  }

  /** M: small records of at most 1,100 bytes; every {@code usedEvery}-th is used (M10: tenth). */
  private static void appendMany(StringBuilder b, int budget, int usedEvery) {
    String unused = new String(jcs(UNUSED_DEFINITION), StandardCharsets.UTF_8);
    String filler = "y".repeat(240);
    String limitation = "\"" + "z".repeat(510) + "\"";
    int written = 0;
    int used = 0;
    for (int r = 0; ; r++) {
      String start;
      if (r % usedEvery == 0) {
        start =
            recordStart(
                "r" + r, refJson(definitionRef(used % REQUIREMENTS)), "{\"p\":\"x\"}", limitation);
      } else {
        start = recordStart("r" + r, unused, "{\"p\":\"unused-record-" + r + "\"}", limitation);
      }
      String record = start + ",\"details\":{\"n\":" + r + ",\"s\":\"" + filler + "\"}}";
      int add = record.length() + (r == 0 ? 0 : 1);
      if (written + add > budget) {
        if (used < REQUIREMENTS) {
          throw new IllegalStateException("too few used records");
        }
        return;
      }
      if (r > 0) {
        b.append(',');
      }
      b.append(record);
      written += add;
      if (r % usedEvery == 0) {
        used++;
      }
    }
  }

  private static byte[] jcs(String text) {
    return Jcs.write(OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value()).value();
  }

  private static String b64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
