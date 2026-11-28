# Briefing: OFF Core Library (`off-core`)

**Status:** draft for `/init` · **Specification:** [Open Fitness Framework (OFF) 0.3 draft](https://github.com/open-fitness-framework/off-specification/blob/main/spec/0.3/open-fitness-framework-spec.md)

## 1 Context

The Open Fitness Framework (OFF) specifies how to describe purpose-specific requirements for data assets (*fitness profiles*), issue signed reports about those assets (*fitness reports*, VC 2.0 credentials secured as ES256 JWS), and evaluate the reports deterministically into an explainable *fitness decision* (FIT, NOT_FIT or NOT_ASSESSABLE).

The reference implementation consists of three components, each built separately:

| Component | Spec roles | Purpose |
| --- | --- | --- |
| OFF Engine (OFE) | Assessor, report issuer | Runs fitness checks on a data asset snapshot, signs reports, optionally publishes them. |
| OFF Catalogue (OFC) | Repository, discovery | Stores and serves reports, profiles, definitions and other pinned artifacts. |
| OFF Evaluator (OVA) | Evaluator | Builds evaluation requests, retrieves inputs, produces fitness decisions. |

`off-core` is the shared foundation of all three. Everything that must behave identically across components lives here: the data model, strict JSON handling, canonicalisation, digests, signatures, trust checks and the deterministic evaluation procedure. If each component implemented these separately, they would drift apart in exactly the details OFF is meant to make interoperable.

A separate repository, `off-conformance`, holds language-neutral conformance test cases (see [Section 7](#7-conformance-and-testing)). It is not part of this project.

## 2 Users

- **Developers of the OFE, OFC and OVA**, who use the library as a Maven dependency.
- **Third-party implementers and agent developers**, who embed the evaluator or the report builder in their own tools.
- **The conformance suite**, which runs the library as one implementation under test.

There are no end users and no UI.

## 3 Scope of the first version: OFF core

The first version implements the **OFF core** completely and no extensions. Section numbers refer to the specification.

### 3.1 Data model and strict JSON (Sections 4, 5, 6, 7.1, 8.2, 9, 11)

- Immutable model types for every OFF object: `AssertionDefinition`, `FitnessProfile` and requirements, report credential and report body with assessment, records and evidence items, `TrustPolicy`, `EvaluationRequest`, `FitnessDecision`, plus `ArtifactRef`, asset binding, scope, coverage and typed values.
- Strict parsing per 4.1:
  - reject duplicate members, non-finite numbers, invalid Unicode and malformed values;
  - enforce the integer range in parameters and details;
  - require absolute URIs, and HTTPS where 4.1 requires it;
  - check the local identifier pattern;
  - check the exact `specVersion`.
- Typed values per 4.2: decimal and integer string grammars, exact arithmetic with `BigDecimal`, unit identity, the operator-to-type matrix. Timestamps follow the UTC format of 4.2.
- Validation of every object's structural and semantic constraints from the field tables, including profile validity (5.1, 5.2) and decision invariants (Section 11).
- Serialisation of all objects to JSON. Digests cover bytes, so the library writes objects in one documented, deterministic byte format.

### 3.2 Canonicalisation and digests (Sections 4.1, 4.3)

- RFC 8785 JCS for parameter equality.
- SHA-256 byte digests and `ArtifactRef` verification.

### 3.3 Artifact resolution (Section 4.3)

- An `ArtifactResolver` interface that maps id + digest to bytes. The library verifies the digest of everything a resolver returns.
- In-memory and local-directory implementations.
- **No network code.** HTTP resolvers, with the controls of Section 13, belong to the components.

### 3.4 Signing and verification (Sections 6.1, 8.1)

- Building the exact credential payload, with the fixed `@context` and `@json` report body, and the exact protected header.
- Signing through a `Signer` interface that returns the raw ES256 signature. A software-key signer (P-256 JWK or PKCS#8) is included for tests and development. KMS and HSM signers belong to the OFE.
- Strict verification per 8.1:
  - verify the original protected-header and payload bytes, without reformatting;
  - use an algorithm allowlist containing only ES256, and reject `none`, HMAC and unknown header members;
  - require the 64-byte R‖S JOSE signature encoding, not DER;
  - reject duplicate members and a legacy `vc` wrapper or JWT claims;
  - take keys only from the trust policy.

### 3.5 Trust policy (Sections 5.3, 8.2)

- Matching issuer, `kid` and `alg` to a trusted-issuer entry; checking definition authorisation (UNAUTHORIZED_DEFINITION).
- Combining profile and policy evidence constraints: intersection of issuers, methods and coverage, the smaller maximum age, and an empty intersection that never weakens acceptance.

### 3.6 Assertion definitions (Section 7.1)

- The generic checks of every record and requirement against its definition: `kind`, `parameterSchema` (JSON Schema 2020-12), `valueType`, `unit`, `range`, `requiredDetails`.
- A **definition plug-in SPI**:
  - plug-ins declare the definitions they support (evaluators MUST declare support, 7.1);
  - they add semantic record checks, such as consistency between a value and its counts (7.3);
  - a definition without a plug-in is UNSUPPORTED_DEFINITION.
- Downloaded definitions never execute code. No domain definitions ship with the library; the illustrative definitions from the specification and its guides serve as test fixtures.

### 3.7 Deterministic evaluation (Sections 10, 11)

- A pure function: evaluation request, resolver, authorised trust policy and plug-ins in, `FitnessDecision` out. No network, no clock: `evaluatedAt` is an input.
- The complete core procedure:
  1. validate and resolve inputs, with evaluation errors returning `result: null`;
  2. authenticate reports;
  3. check subject, scope and time;
  4. apply the half-open validity interval, freshness from `assessment.endedAt` and timestamp ordering;
  5. deduplicate identical reports and quarantine REPORT_ID_EQUIVOCATION;
  6. match records exactly, including PARAMETERS_MISMATCH tracing;
  7. admit records under the combined constraints;
  8. assign PASS / FAIL / UNKNOWN / CONFLICT and aggregate under the core conjunction rule.
- Decisions with complete traces, core reason codes, `errors` and `limitations`, accounting for every input report (Section 11).
- The result does not depend on report order.
- **Extensions:** a profile, policy or request that declares any extension yields an evaluation error with UNSUPPORTED_EXTENSION. A report that declares one is excluded with UNSUPPORTED_EXTENSION.

### 3.8 Producer helpers

- Builders and validators for report bodies and records, so that the OFE cannot produce structurally invalid reports. This covers the 6.3 rules for tests and measurements, for example no EARL outcome on a measurement and no value on a failed measurement.
- Builders for evaluation requests and profiles.

## 4 Out of scope for the first version

- Extensions E1 to E5: selection scopes and sampled coverage, retrievable evidence, composition, credential status, portable replay. They follow in later versions, in that order of priority: E4, E2, E1, E3, E5.
- Network access of any kind, discovery, catalogue storage, scheduling and monitoring.
- KMS and HSM signer implementations, and key distribution.
- Domain definitions and assessment engines, including GDAL, rasterio and validators.
- RDF / JSON-LD projection of reports (Section 6.3.1) and signing of decisions (Section 11, MAY).
- Any UI or service; the library has no HTTP API.

## 5 Constraints

- **Language: Java.** The stack details are for `/init`. Recommendation: Java 21 LTS, Maven, publishable to Maven Central.
- **Few, mature dependencies.** Candidates to confirm at `/init`:
  - Jackson, with duplicate detection;
  - Nimbus JOSE+JWT or jose4j for ES256;
  - `java-json-canonicalization` for RFC 8785;
  - networknt `json-schema-validator` for JSON Schema 2020-12.
- **Runtime behaviour:** thread-safe, immutable model objects, no global state, no runtime network or file access except through the provided resolver implementations.
- **Data protection:** the library processes no personal data itself. Reports may reference sensitive evidence, but the library never retrieves it.
- **Factory runtime:** the Software Factory job image ships Node and Python only, so a `.factory/Dockerfile` with a JDK is needed.
- **Spec tracking:** the library tracks `0.3-draft`. Ambiguities found during implementation are raised as issues against the specification repository rather than resolved silently in code.

## 6 Success criteria

- Every core case of Section 15.1 produces the expected outcome.
- Appendix A of the spec and the core-only guides evaluate to their documented decisions: tree-vitality orthoimagery and the INSPIRE road network. The clinical trial guide, which uses E1, E2 and E4, yields an evaluation error with UNSUPPORTED_EXTENSION.
- Identical inputs produce byte-identical decisions, regardless of report order.
- Signature verification rejects every adversarial case in 8.1: `alg` `none`, HMAC, DER signatures, extra header members, reformatted payloads, keys not in the policy.
- The `off-conformance` suite passes once it exists.

## 7 Conformance and testing

- The library's own tests include unit tests per module and the success criteria above.
- `off-conformance` is a separate, language-neutral repository: test cases as files (inputs, test keys, signed reports, expected decisions) plus a small command-line protocol that an implementation under test must support. The library includes it as a pinned test dependency.
- `off-core` ships a thin CLI module, the conformance adapter, that implements the `off-conformance` adapter protocol (`evaluate`, `verify`, `validate`, `sign`, `info`). It resolves artifacts only through the case's artifact index, using the local-directory resolver, and never accesses the network. The protocol itself is specified in `off-conformance`.

## 8 Candidate feature map

Proposal for `/init`, in build order:

| # | Feature | Depends on |
| --- | --- | --- |
| 1 | Strict JSON parsing, typed values, timestamps | — |
| 2 | Model types and validation of all OFF objects | 1 |
| 3 | JCS, SHA-256 digests, `ArtifactRef`, resolver interface and implementations | 1 |
| 4 | Credential payload building, ES256 signing (Signer SPI) and strict verification | 2, 3 |
| 5 | Assertion definition checks and plug-in SPI | 2, 3 |
| 6 | Trust policy matching and constraint combination | 2, 4 |
| 7 | Deterministic evaluation and decision building | 4, 5, 6 |
| 8 | Producer helpers for reports, requests and profiles | 2, 4 |
| 9 | Spec examples and guides as end-to-end tests | 7, 8 |
| 10 | Conformance adapter CLI for `off-conformance` | 7, 8 |

## 9 Open questions for `/init`

- Java version, build tool, Maven coordinates and package names.
- License. The specification's own license is not yet decided.
- The deterministic JSON byte format the library writes, for example JCS output or a fixed pretty-print.
- Directory layout of the local-directory resolver. It should accept the `off-conformance` artifact index format.
