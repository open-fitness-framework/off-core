package org.openfitnessframework.off.core.eval;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.jose.SoftwareSigner;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;

/**
 * Fixtures of the evaluation tests: Appendix A.1–A.4, A.3 pinning TEST ONLY key 1 (PROJ-6) under
 * the A.3 key id (off-specification#17), reports signed with it, and a small case builder.
 */
final class EvalFixtures {

  static final String ISSUER = "https://validator.example/issuer";
  static final String OTHER_ISSUER = "https://other.example/issuer";
  static final String KID = "https://validator.example/issuer#key-1";
  static final String X1 = "tDY5NpuD_SyaEAeVF-s-hpVtafsANDxg4cdkh32kGEg";
  static final String Y1 = "H-1UUJKIPjH8ygGsZR5YS1Yiqm_E3DhThwf-sZRlhYk";
  static final String X3 = "AtzLA5IfVAFhImVEhK9-bKKBikaQNRimYcydL-Fntuo";
  static final String Y3 = "GvViwnnI1qk1rWao51WAz3Y6FZtC1Z6r0eoCuUCQYco";
  static final String PROFILE_ID = "https://profiles.example.org/building-heights/1.0.0.json";
  static final String POLICY_ID = "https://city.example/policies/off/3.json";
  static final String REPORT_ID = "https://validator.example/reports/2026-0042";

  private EvalFixtures() {}

  static byte[] resource(String name) {
    try (InputStream in =
        Objects.requireNonNull(EvalFixtures.class.getResourceAsStream(name), name)) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  static byte[] jcs(JsonValue tree) {
    return Jcs.write(tree).value();
  }

  static ArtifactRef pin(String id, byte[] bytes) {
    return new ArtifactRef(id, Digests.sha256(bytes));
  }

  /** Appendix A.1. */
  static JsonValue profile() {
    return OffJson.parse(resource("/spec/a1-profile.json")).value();
  }

  /** Appendix A.3 with the key coordinates of TEST ONLY key 1. */
  static JsonValue policy() {
    String text =
        new String(resource("/spec/a3-trust-policy-on-curve-key.json"), StandardCharsets.UTF_8);
    return json(text.replace(X3, X1).replace(Y3, Y1));
  }

  /** Appendix A.2 (the JWS payload). */
  static JsonValue a2() {
    return OffJson.parse(resource("/spec/a2-report-credential.json")).value();
  }

  /** Appendix A.4. */
  static JsonValue a4() {
    return OffJson.parse(resource("/spec/a4-request.json")).value();
  }

  static SoftwareSigner signer(int n) {
    JsonObject keyFile =
        (JsonObject) OffJson.parse(resource("/keys/test-key-" + n + ".json")).value();
    JsonValue jwk = Objects.requireNonNull(keyFile.members().get("jwk"));
    return SoftwareSigner.fromJwk(new String(jcs(jwk), StandardCharsets.UTF_8));
  }

  /** Signs JCS bytes of a payload tree with key 1 under the A.3 key id. */
  static byte[] sign(JsonValue payload) {
    return sign(jcs(payload), KID, 1);
  }

  /** Signs raw payload bytes with test key n under a kid. */
  static byte[] sign(byte[] payload, String kid, int key) {
    String header =
        b64(
            ("{\"alg\":\"ES256\",\"cty\":\"vc\",\"kid\":\"" + kid + "\",\"typ\":\"vc+jwt\"}")
                .getBytes(StandardCharsets.UTF_8));
    String input = header + "." + b64(payload);
    byte[] signature = signer(key).sign(input.getBytes(StandardCharsets.US_ASCII));
    return (input + "." + b64(signature)).getBytes(StandardCharsets.US_ASCII);
  }

  static String b64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** The same payload as {@link #sign(JsonValue)} with other (non-JCS) bytes: a leading space. */
  static byte[] signSpaced(JsonValue payload) {
    byte[] jcs = jcs(payload);
    byte[] spaced = new byte[jcs.length + 1];
    spaced[0] = ' ';
    System.arraycopy(jcs, 0, spaced, 1, jcs.length);
    return sign(spaced, KID, 1);
  }

  /** A.2 with a value replaced at a pointer (JSON text). */
  static JsonValue a2With(String pointer, String jsonText) {
    return with(a2(), pointer, json(jsonText));
  }

  static String codes(List<DecisionError> errors) {
    return String.join(",", errors.stream().map(DecisionError::code).toList());
  }

  static List<String> reasons(InventoryEntry entry) {
    return switch (entry) {
      case InventoryEntry.Excluded e -> names(e.reasons());
      case InventoryEntry.Quarantined q -> names(q.reasons());
      default -> List.of();
    };
  }

  private static List<String> names(List<ReportReason> reasons) {
    return reasons.stream().map(r -> r.code().specName()).toList();
  }

  // ---------------------------------------------------------------- JSON editing

  static JsonValue with(JsonValue root, String pointer, JsonValue value) {
    return update(root, tokens(pointer), 0, value);
  }

  static JsonValue with(JsonValue root, String pointer, String jsonText) {
    return with(root, pointer, json(jsonText));
  }

  static JsonValue without(JsonValue root, String pointer) {
    return update(root, tokens(pointer), 0, null);
  }

  private static JsonValue update(
      JsonValue node, List<String> tokens, int index, @Nullable JsonValue value) {
    String token = tokens.get(index);
    boolean last = index == tokens.size() - 1;
    if (node instanceof JsonObject o) {
      Map<String, JsonValue> members = new LinkedHashMap<>(o.members());
      if (last) {
        if (value == null) {
          members.remove(token);
        } else {
          members.put(token, value);
        }
      } else {
        members.put(
            token, update(Objects.requireNonNull(members.get(token)), tokens, index + 1, value));
      }
      return new JsonObject(members);
    }
    List<JsonValue> elements = new ArrayList<>(((JsonArray) node).elements());
    int i = Integer.parseInt(token);
    if (last) {
      if (value == null) {
        elements.remove(i);
      } else {
        elements.set(i, value);
      }
    } else {
      elements.set(i, update(elements.get(i), tokens, index + 1, value));
    }
    return new JsonArray(elements);
  }

  private static List<String> tokens(String pointer) {
    List<String> tokens = new ArrayList<>();
    for (String raw : pointer.substring(1).split("/", -1)) {
      tokens.add(raw.replace("~1", "/").replace("~0", "~"));
    }
    return tokens;
  }

  // ---------------------------------------------------------------- case builder

  static SupportedDefinitions noDefinitions() {
    Validation<SupportedDefinitions> set = SupportedDefinitions.build(List.of());
    return set.value();
  }

  /**
   * One evaluation case: A.4 with A.1 and A.3 (test key) pinned to their actual bytes and an empty
   * report list. Every artifact added is put into an in-memory resolver.
   */
  static final class Case {
    byte[] profileBytes = jcs(EvalFixtures.profile());
    byte[] policyBytes = jcs(EvalFixtures.policy());
    @Nullable Set<ArtifactRef> authorized;
    SupportedDefinitions definitions = noDefinitions();
    EvaluationLimits limits = EvaluationLimits.DEFAULTS;
    UnaryOperator<JsonValue> requestEdit = r -> r;
    final List<ArtifactRef> reports = new ArrayList<>();
    final Map<String, List<byte[]>> extra = new LinkedHashMap<>();
    boolean resolveProfile = true;
    boolean resolvePolicy = true;

    Case profile(JsonValue tree) {
      profileBytes = jcs(tree);
      return this;
    }

    Case policy(JsonValue tree) {
      policyBytes = jcs(tree);
      return this;
    }

    Case request(UnaryOperator<JsonValue> edit) {
      UnaryOperator<JsonValue> before = requestEdit;
      requestEdit = r -> edit.apply(before.apply(r));
      return this;
    }

    ArtifactRef profileRef() {
      return pin(PROFILE_ID, profileBytes);
    }

    ArtifactRef policyRef() {
      return pin(POLICY_ID, policyBytes);
    }

    /** Adds report bytes to the resolver and to reportResources. */
    ArtifactRef report(String id, byte[] bytes) {
      ArtifactRef ref = pin(id, bytes);
      add(id, bytes);
      reports.add(ref);
      return ref;
    }

    /** Adds a reference to reportResources without bytes in the resolver. */
    Case reference(ArtifactRef ref) {
      reports.add(ref);
      return this;
    }

    /** Puts bytes into the resolver only. */
    Case add(String id, byte[] bytes) {
      extra.computeIfAbsent(id, k -> new ArrayList<>()).add(bytes.clone());
      return this;
    }

    JsonValue requestTree() {
      List<JsonValue> resources = new ArrayList<>();
      for (ArtifactRef ref : reports) {
        resources.add(ref.toJson());
      }
      JsonValue r = a4();
      r = with(r, "/profile", profileRef().toJson());
      r = with(r, "/trustPolicy", policyRef().toJson());
      r = with(r, "/reportResources", new JsonArray(resources));
      return requestEdit.apply(r);
    }

    byte[] requestBytes() {
      return jcs(requestTree());
    }

    InMemoryResolver resolver() {
      InMemoryResolver.Builder b = InMemoryResolver.builder();
      if (resolveProfile) {
        b.add(PROFILE_ID, profileBytes);
      }
      if (resolvePolicy) {
        b.add(POLICY_ID, policyBytes);
      }
      extra.forEach((id, list) -> list.forEach(bytes -> b.add(id, bytes)));
      return b.build();
    }

    PreparationResult prepare() {
      return EvaluationPreparation.prepare(
          requestBytes(),
          resolver(),
          authorized == null ? Set.of(policyRef()) : authorized,
          definitions,
          limits);
    }

    PreparedEvaluation prepared() {
      PreparationResult result = prepare();
      if (result instanceof EvaluationError e) {
        throw new AssertionError("expected a prepared evaluation: " + e.errors());
      }
      return (PreparedEvaluation) result;
    }

    List<DecisionError> errors() {
      PreparationResult result = prepare();
      if (result instanceof EvaluationError e) {
        return e.errors();
      }
      throw new AssertionError("expected an evaluation error: " + result);
    }

    /** The single inventory entry of a case with one report. */
    InventoryEntry only() {
      List<InventoryEntry> inventory = prepared().inventory();
      if (inventory.size() != 1) {
        throw new AssertionError("expected one entry: " + inventory);
      }
      return inventory.getFirst();
    }
  }
}
