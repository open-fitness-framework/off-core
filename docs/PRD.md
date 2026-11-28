# Product Requirements Document

> Created with `/init` on 2026-11-28 from [`docs/briefing.md`](briefing.md). Specification: [Open Fitness Framework (OFF) 0.3 draft](https://github.com/open-fitness-framework/off-specification/blob/main/spec/0.3/open-fitness-framework-spec.md).

## Vision

off-core is the shared Java foundation of the OFF reference implementation: the OFF Engine (OFE), the OFF Catalogue (OFC) and the OFF Evaluator (OVA). Everything that must behave identically across these components lives here, in one place:

- the data model and strict JSON handling;
- canonicalisation, digests and signatures;
- trust checks and the deterministic evaluation procedure.

If each component implemented these separately, they would drift apart in exactly the details OFF is meant to make interoperable. off-core makes "the same input gives the same, explainable fitness decision" a property of shared code, not of discipline.

## Target group

- **Developers of the OFE, OFC and OVA**, who use off-core as a Maven dependency and need a correct, strict and stable API.
- **Third-party implementers and agent developers**, who embed the evaluator or the report builder in their own tools. They need clear documentation linked to the specification, and permissive licensing.
- **The `off-conformance` suite**, which runs off-core as one implementation under test through the conformance adapter.

There are no end users and no UI.

## Core functions (roadmap)

The first version implements the complete **OFF core** of specification 0.3-draft and no extensions:

- strict parsing, validation and deterministic JCS serialisation of all OFF objects;
- SHA-256 artifact digests with verified resolution;
- ES256 report credentials, with strict verification against the trust policy only;
- trust policy matching, assertion definition checks with a plug-in SPI;
- the deterministic evaluation procedure as a pure function;
- producer helpers;
- a conformance adapter CLI.

Extensions E1–E5 follow in later versions (priority E4, E2, E1, E3, E5). The release to Maven Central closes the first version. The feature list is in [`features/INDEX.md`](../features/INDEX.md).

## Success criteria

- Every core case of specification Section 15.1 produces the expected outcome.
- Appendix A of the specification and the core-only guides evaluate to their documented decisions: tree-vitality orthoimagery and the INSPIRE road network. The clinical trial guide (uses E1, E2, E4) yields an evaluation error with `UNSUPPORTED_EXTENSION`.
- Identical inputs produce byte-identical decisions, regardless of report order.
- Signature verification rejects every adversarial case of Section 8.1:
  - `alg` `none` and HMAC;
  - DER signatures;
  - extra header members;
  - reformatted payloads;
  - keys not in the trust policy.
- The `off-conformance` suite passes once it exists.
- Quality gates hold on `main`: at least 90 % line and 85 % branch coverage in `off-core`, and no Error Prone / NullAway findings.
- `org.open-fitness-framework:off-core` is available on Maven Central.

## Constraints

- **Language and build:** Java 21 as the minimum version (tested on 21 and 25), Maven with the wrapper, multi-module (`off-core`, `off-conformance-adapter`). Details in [`docs/stack.md`](stack.md).
- **Coordinates:** groupId `org.open-fitness-framework`, base package `org.openfitnessframework.off`.
- **License:** Apache License 2.0.
- **Dependencies:** few and mature: Jackson, `java-json-canonicalization`, networknt `json-schema-validator`. ES256/JWS uses the JDK's crypto only, with no JOSE library at runtime.
- **Runtime behaviour:**
  - thread-safe, immutable model objects, no global state;
  - no network access and no file access except through the provided resolver implementations;
  - no clock: `evaluatedAt` is an input.
- **Byte format:** everything off-core writes is RFC 8785 JCS (UTF-8, no BOM, no trailing newline). Verification always uses the original bytes received.
- **Artifact index format:** off-core defines the index format of the local-directory resolver (`artifacts.json`: `id`, `digest`, `path`) and proposes it to `off-conformance`.
- **Spec tracking:** off-core tracks `0.3-draft`. Ambiguities are raised as issues against the specification repository, not resolved silently in code.
- **Data protection:** off-core processes no personal data itself. Reports may reference sensitive evidence, but the library never retrieves it.
- **Hosting:** none. off-core is a library published to Maven Central, not a service. See [`docs/operations.md`](operations.md).
- **UI language(s):** none. off-core has no UI. Messages in violations and decisions, Javadoc and CLI output are in English.
- **Factory runtime:** the job image needs a JDK (`.factory/Dockerfile`).

## Non-goals

- Extensions E1–E5 (selection scopes and sampled coverage, retrievable evidence, composition, credential status, portable replay). Objects that declare an extension are rejected with `UNSUPPORTED_EXTENSION`.
- Network access of any kind (HTTP resolvers and the controls of Section 13 belong to the components), discovery, catalogue storage, scheduling, monitoring.
- KMS and HSM signers, key distribution.
- Domain definitions and assessment engines (GDAL, rasterio, validators).
- RDF / JSON-LD projection of reports (Section 6.3.1) and signing of decisions.
- Any UI, service or HTTP API.
