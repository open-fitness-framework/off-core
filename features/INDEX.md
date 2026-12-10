# Features

> Central overview. `/init` created the feature map, `/write-spec` writes the specs, the factory maintains the status.

Next free ID: PROJ-20

| ID | Feature | Type | Status | Folder |
|----|---------|------|--------|--------|
| PROJ-1 | Conventions check | Platform | Deployed | [PROJ-1-conventions-check](PROJ-1-conventions-check/) |
| PROJ-2 | CI (Maven, Java 21 and 25) | Platform | Deployed | [PROJ-2-ci-test](PROJ-2-ci-test/) |
| PROJ-3 | Strict JSON parsing, typed values, timestamps | Product | Deployed | [PROJ-3-strict-json-typed-values](PROJ-3-strict-json-typed-values/) |
| PROJ-4 | Shared types and fitness reports (model, validation, round trip) | Product | Deployed | [PROJ-4-shared-types-fitness-reports](PROJ-4-shared-types-fitness-reports/) |
| PROJ-5 | JCS, SHA-256 digests, `ArtifactRef`, resolvers (index + content-addressed) | Product | Deployed | [PROJ-5-jcs-digests-resolvers](PROJ-5-jcs-digests-resolvers/) |
| PROJ-6 | Credential payload, ES256 signing (Signer SPI), strict verification | Product | Deployed | [PROJ-6-es256-signing-verification](PROJ-6-es256-signing-verification/) |
| PROJ-7 | Assertion definition checks and plug-in SPI | Product | Deployed | [PROJ-7-definition-checks-plugins](PROJ-7-definition-checks-plugins/) |
| PROJ-8 | Trust policy matching and constraint combination | Product | Deployed | [PROJ-8-trust-policy-matching](PROJ-8-trust-policy-matching/) |
| PROJ-9 | Evaluation A: inputs, authentication, time, dedup (steps 1–5) | Product | Deployed | [PROJ-9-evaluation-inputs-authentication](PROJ-9-evaluation-inputs-authentication/) |
| PROJ-10 | Evaluation B: matching, admission, aggregation, decision (steps 6–8) | Product | Deployed | [PROJ-10-evaluation-matching-decision](PROJ-10-evaluation-matching-decision/) |
| PROJ-11 | Producer helpers: records, report issuing, requests, pre-flight check | Product | Deployed | [PROJ-11-producer-helpers](PROJ-11-producer-helpers/) |
| PROJ-12 | Spec examples and guides as end-to-end tests | Product | Deployed | [PROJ-12-specification-examples-e2e](PROJ-12-specification-examples-e2e/) |
| PROJ-13 | Conformance adapter CLI | Product | Deployed | [PROJ-13-conformance-adapter](PROJ-13-conformance-adapter/) |
| PROJ-14 | Release to Maven Central | Product | Deployed | [PROJ-14-release-maven-central](PROJ-14-release-maven-central/) |
| PROJ-15 | Profiles, assertion definitions, trust policies, requests, decisions (model, validation, round trip) | Product | Deployed | [PROJ-15-profiles-policies-requests-decisions](PROJ-15-profiles-policies-requests-decisions/) |
| PROJ-16 | Follow-up to the specification decisions (`requiredExtensions: []`, decided rules in docs) | Product | Done | [PROJ-16-spec-decisions-follow-up](PROJ-16-spec-decisions-follow-up/) |
| PROJ-17 | Release on the shared release component (factory-pipelines v0.4.0) | Platform | Done | [PROJ-17-shared-release-component](PROJ-17-shared-release-component/) |
| PROJ-18 | Memory per verified report in an evaluation (slim inventory, one call, 600 MB gate) | Product | Planned | [PROJ-18-evaluation-memory](PROJ-18-evaluation-memory/) |
| PROJ-19 | Caller-stated evidence set (optional first `limitations` line from the caller) | Product | Planned | [PROJ-19-caller-stated-evidence-set](PROJ-19-caller-stated-evidence-set/) |
| PROJ-20 | Memory measurement run (seven sets, smallest heap, before and after, manual workflow) | Product | Planned | [PROJ-20-memory-measurement-run](PROJ-20-memory-measurement-run/) |

**Build order:**
```
P0: PROJ-1 → PROJ-2 → PROJ-3 → PROJ-4 → PROJ-5 ∥ PROJ-15 → PROJ-6 ∥ PROJ-7 ∥ PROJ-16 → PROJ-8 → PROJ-9 → PROJ-10
P1: PROJ-11 (needs PROJ-10) ∥ PROJ-12 (needs PROJ-10) → PROJ-13 (needs PROJ-10, PROJ-11) → PROJ-14 (needs PROJ-12) → PROJ-17 (needs PROJ-14)
P2: PROJ-18 (needs PROJ-9, PROJ-10; changes their code) → PROJ-19 (needs PROJ-18; changes PROJ-10's code) ∥ PROJ-20 (needs PROJ-18; test code, workflow and docs only)
Product features start as soon as PROJ-2 is done.
```

Dependencies in detail: PROJ-4 ← 3 · PROJ-5 ← 4 · PROJ-15 ← 4 · PROJ-16 ← 15 · PROJ-6 ← 4, 5 · PROJ-7 ← 5, 15 · PROJ-8 ← 6, 15 · PROJ-9 ← 6, 7, 8 · PROJ-10 ← 9 · PROJ-11 ← 10 · PROJ-12 ← 10 · PROJ-13 ← 10, 11 · PROJ-14 ← 12 · PROJ-17 ← 13, 14 · PROJ-18 ← 5, 6, 7, 9, 10 · PROJ-19 ← 10, 18 · PROJ-20 ← 18

**Status:** Roadmap (planned) → Planned (spec done) → Architected → In Progress → In Review → Approved (QA passed) → Deployed
