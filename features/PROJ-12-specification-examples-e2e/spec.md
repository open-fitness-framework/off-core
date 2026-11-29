# PROJ-12: Specification Examples and Guides as End-to-End Tests

**Status:** Planned
**Created:** 2026-11-29

## Dependencies
- PROJ-10 (`Evaluator`) and with it PROJ-3 to PROJ-9 and PROJ-15: must be merged before this feature is built.
- The worked examples of the specification, `off-specification` `spec/0.3/examples/` (off-specification#20–#24): Appendix A, the INSPIRE road network, the tree-vitality orthoimagery and the clinical trial guides, each with an artifact index, readable report credentials, TEST ONLY keys and expected decisions.
- Not PROJ-11 and not PROJ-13: the tests use the library directly.

## User Stories
- As a maintainer of off-core I want every worked example of the specification to run through off-core end to end, so that a deviation from the specification's documented decisions shows up as a failing test.
- As a specification editor I want a failing example to name the example and the guide section, so that I can tell whether off-core or the example is wrong.
- As a reviewer of a specification update I want the examples in off-core to change only in a deliberate pull request, so that the tests show exactly what the update changed.

## Out of Scope
- Running the examples through the conformance adapter, and `off-conformance` cases: PROJ-13 and `off-conformance`.
- Domain plug-ins for the guides' definitions; all definitions are supported "generic only", except the §7.3 test plug-in of PROJ-7.
- Reproducing the clinical trial guide's E1/E2/E4 decisions (status lists and evidence are not part of the examples; off-core supports no extension).
- Adversarial variants (tampered JWS, wrong keys, broken JSON): covered by PROJ-3 to PROJ-10 and `off-conformance`.
- Downloading examples during the build, git submodules, committing JWS.
- Changing the examples themselves; findings go to `off-specification` as issues.

## Acceptance Criteria

### Vendored examples
- [ ] AC-1: Given the off-core repository, then the four example folders of `off-specification` `spec/0.3/examples/` (`appendix-a`, `inspire-road-network`, `tree-vitality-orthoimagery`, `clinical-trial-submission`), including their `src/keys/TEST-ONLY-*.private.jwk.json` and `src/manifest.json`, are copied into the off-core test resources unchanged (byte for byte), without any `*.jwt` file.
- [ ] AC-2: Given the copy, then a file next to it records the source repository, the full `off-specification` commit SHA and the date of the copy.
- [ ] AC-3: Given a commit SHA of `off-specification`, when the sync script is run by a person, then it replaces the copy with exactly the example folders of that commit (no JWS) and updates the record of AC-2; the build never runs it and never accesses the network.
- [ ] AC-4: Given the copy, then a test checks that every file listed in each example's `artifacts.json` exists, except the `*.jwt` files, and that every committed file in it has the digest the index states.

### Generated report JWS (RFC 6979)
- [ ] AC-5: Given each report of an example (`src/manifest.json` entries with `sign`), when the tests prepare the example, then they create the JWS from the committed `*.credential.json`: header `{"alg":"ES256","cty":"vc","kid":<kid>,"typ":"vc+jwt"}` and payload as JCS (PROJ-5), signed with deterministic ECDSA (RFC 6979) and the TEST ONLY key named in the manifest; BouncyCastle is used for this in test scope only.
- [ ] AC-6: Given a generated JWS, then its SHA-256 equals the digest of that JWS in `artifacts.json`; otherwise the test fails with the message "example <name> out of sync: <report>" before any evaluation.
- [ ] AC-7: Given the main code of `off-core` and the adapter, then neither depends on BouncyCastle; the dependency is declared with test scope and is listed in `docs/stack.md` (changed by the human together with this spec).

### Validation and verification
- [ ] AC-8: Given every OFF object of Appendix A, the INSPIRE guide and the tree-vitality guide (definitions, profile, trust policy, requests, report credentials, expected decisions), when it is read with the matching PROJ-4/PROJ-15 reader, then there is no violation, and converting it back gives the same JSON tree. Given the clinical trial guide, then every object that declares or uses an extension yields at least one violation and only violations with code `UNSUPPORTED_EXTENSION`; an object without extensions (its definition) is read without violation and round-trips.
- [ ] AC-9: Given every generated JWS of Appendix A, the INSPIRE guide and the tree-vitality guide, when it is verified with PROJ-6 and the PROJ-8 key lookup of the example's trust policy, then verification succeeds and the credential equals the committed `*.credential.json`. Given a generated JWS of the clinical trial guide, then the signature verifies with the policy's key, and verification then rejects the report with violations that all have code `UNSUPPORTED_EXTENSION`.

### Evaluation
- [ ] AC-10: Given each request of Appendix A, the INSPIRE guide and the tree-vitality guide, when it is evaluated with the PROJ-10 `Evaluator` – resolver over the example's `artifacts.json` plus the generated JWS, the example's trust policy authorized, every definition of the example supported "generic only" except Appendix A's `attribute-completeness` with the PROJ-7 §7.3 test plug-in, default limits, and the expected decision's `id`, `decidedAt` and `evaluator` as inputs – then the decision equals the expected decision in every member except `limitations`.
- [ ] AC-11: Given Appendix A, then `limitations` equals the expected decision's as well; given a guide, then the decision has the same number of `limitations` lines as the expected decision.
- [ ] AC-12: Given each request of the clinical trial guide, when it is evaluated as in AC-10, then the decision is an evaluation error with `result` `null` whose `errors` are non-empty and all have code `UNSUPPORTED_EXTENSION` (one per extension the request declares).
- [ ] AC-13: Given each request of AC-10, when it is evaluated a second time with `reportResources` in reverse order (the reordered request added to the resolver under its own digest, with the expected decision's `request` replaced accordingly), then the decision's JCS bytes equal those of the first evaluation except the `request` member.
- [ ] AC-14: Given a failing comparison, then the test names the example, the request and the first differing JSON Pointer, and its display name names the example and the guide section (e.g. "INSPIRE guide §7: decision for snapshot 1").

### Quality
- [ ] AC-15: Given the tests of this feature, then they use no network and no clock, run in the normal `./mvnw -B verify`, and the coverage gates hold.
- [ ] AC-16: Given the specification PR sequence, then the vendored copy is taken from an `off-specification` commit that contains all four examples (off-specification#24 merged).

## Edge Cases
- EC-1: The sync script is run with a commit that has no `spec/0.3/examples/` → it fails and leaves the existing copy untouched.
- EC-2: An example gains a new report in a later specification commit → after the sync, AC-5/AC-6 generate and check it without code changes (driven by `src/manifest.json`).
- EC-3: An expected decision in the specification is wrong → the test fails at AC-10 with the first differing pointer; the finding goes to `off-specification`, the test is not adjusted to off-core's output.
- EC-4: A future guide is added to `spec/0.3/examples/` → the tests pick it up after a sync if it has expected decisions; a guide using extensions is evaluated as in AC-12.
- EC-5: The generated JWS of RA2 in the clinical trial guide carries `corrects` → its signature verifies and it is rejected with `UNSUPPORTED_EXTENSION` only (AC-9); `corrects` plays no role.

## Technical Requirements (optional)
- Follows `docs/stack.md`; BouncyCastle (`bcprov`) in test scope only, like Nimbus.
- Uses the public API of PROJ-4 to PROJ-10 and PROJ-15; no test reaches into `.internal` packages.

## Open Questions
- [ ] _none_

## Product Decisions
- The examples are vendored into the test resources, pinned to an `off-specification` commit and updated only by a person with a sync script; no submodule, no download during the build (2026-11-29).
- JWS are generated in the tests with RFC 6979 (BouncyCastle, test scope) and checked against the pinned digests first; they are never committed (secret scanners flag JWS) (2026-11-29).
- Every object is validated, every report verified, every request evaluated and compared with the expected decision except `limitations` (free text; the guides word the first line slightly differently from Appendix A); clinical trial requests must give `UNSUPPORTED_EXTENSION`; each evaluation is repeated with reversed report order (2026-11-29).
- All example definitions are supported "generic only", Appendix A's `attribute-completeness` with the §7.3 test plug-in; no guide plug-ins in the adapter are needed (2026-11-29).
- PROJ-12 depends only on PROJ-10, not on PROJ-11 or PROJ-13 (2026-11-29).
- Revision 2026-11-29 (factory question in issue #59): the clinical trial objects declare E1, E2 and E4, and off-core reports `UNSUPPORTED_EXTENSION` once per declared extension (PROJ-4, PROJ-9, PROJ-15). AC-8, AC-9, AC-12 and EC-5 now expect only `UNSUPPORTED_EXTENSION` for them instead of no violation or exactly one error; off-core is not changed. Any other code is a finding, not a reason to relax the test. IDs unchanged (2026-11-29).
