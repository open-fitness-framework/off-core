# Features

> Central overview. `/init` created the feature map, `/write-spec` writes the specs, the factory maintains the status.

Next free ID: PROJ-15

| ID | Feature | Type | Status | Folder |
|----|---------|------|--------|--------|
| PROJ-1 | Conventions check | Platform | In Review | [PROJ-1-conventions-check](PROJ-1-conventions-check/) |
| PROJ-2 | CI (Maven, Java 21 and 25) | Platform | Architected | [PROJ-2-ci-test](PROJ-2-ci-test/) |
| PROJ-3 | Strict JSON parsing, typed values, timestamps | Product | Planned | [PROJ-3-strict-json-typed-values](PROJ-3-strict-json-typed-values/) |
| PROJ-4 | Model types and validation of all OFF objects | Product | Roadmap | |
| PROJ-5 | JCS, SHA-256 digests, `ArtifactRef`, resolvers (index + content-addressed) | Product | Roadmap | |
| PROJ-6 | Credential payload, ES256 signing (Signer SPI), strict verification | Product | Roadmap | |
| PROJ-7 | Assertion definition checks and plug-in SPI | Product | Roadmap | |
| PROJ-8 | Trust policy matching and constraint combination | Product | Roadmap | |
| PROJ-9 | Evaluation A: inputs, authentication, time, dedup (steps 1–5) | Product | Roadmap | |
| PROJ-10 | Evaluation B: matching, admission, aggregation, decision (steps 6–8) | Product | Roadmap | |
| PROJ-11 | Producer helpers for reports, requests, profiles | Product | Roadmap | |
| PROJ-12 | Spec examples and guides as end-to-end tests | Product | Roadmap | |
| PROJ-13 | Conformance adapter CLI | Product | Roadmap | |
| PROJ-14 | Release to Maven Central | Product | Roadmap | |

**Build order:**
```
P0: PROJ-1 → PROJ-2 → PROJ-3 → PROJ-4 ∥ PROJ-5 → PROJ-6 ∥ PROJ-7 → PROJ-8 → PROJ-9 → PROJ-10
P1: PROJ-11 (needs PROJ-4, PROJ-6) → PROJ-12 (needs PROJ-10, PROJ-11) ∥ PROJ-13 (needs PROJ-10, PROJ-11) → PROJ-14 (needs PROJ-12)
Product features start as soon as PROJ-2 is done.
```

Dependencies in detail: PROJ-4 ← 3 · PROJ-5 ← 3 · PROJ-6 ← 4, 5 · PROJ-7 ← 4, 5 · PROJ-8 ← 4, 6 · PROJ-9 ← 6, 7, 8 · PROJ-10 ← 9 · PROJ-11 ← 4, 6 · PROJ-12 ← 10, 11 · PROJ-13 ← 10, 11 · PROJ-14 ← 12

**Status:** Roadmap (planned) → Planned (spec done) → Architected → In Progress → In Review → Approved (QA passed) → Deployed
