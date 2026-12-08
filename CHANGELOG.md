# Changelog

All notable changes to off-core are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).
While the OFF specification is a draft, versions stay at `0.x`.

## [Unreleased]

## [0.2.0] - 2026-12-08

Validation follows more of the specification's decided rules, so some objects that 0.1.0 accepted
are now rejected or reported with another code (see "Fixed").

### Added
- The conformance adapter's `info` result declares `protocolVersion` 1, the version of the
  off-conformance adapter protocol it implements.

### Changed
- Releases run on the shared release component of factory-pipelines (v0.4.0). Maven Central
  receives the same modules, files, signatures and SBOMs as before; the bundle is now signed after
  the approval from exactly the files the checks built, after a preflight of the secrets and the
  signing key. A tag `vX.Y.Z-rc.N` is a publish rehearsal: Central only validates the bundle.
- The GitHub Release's `SHA256SUMS` covers the files attached to it (the runnable adapter JAR);
  JARs from Maven Central are verified with their GPG signature and build provenance attestation.
  Attestations are signed by the release component: verify them with
  `gh attestation verify <jar> --repo open-fitness-framework/off-core --signer-repo thorsten-reitz/factory-pipelines`.

### Fixed
- Fitness decisions: reason codes are checked against the closed list of §11
  (off-specification#26). Every code is a listed code or an implementation code `X_…`; each
  `reasons` array and the `errors` contain at least one listed code; the reasons of a requirement
  result contain the code of its outcome and no code of another outcome. Extension codes of E2 and
  E4 are rejected with `UNSUPPORTED_EXTENSION`, like the extensions themselves.
- Evaluation requests: entries of `reportResources` with the same id must have the same digest
  (§9, off-specification#29); a second digest for an id is `INVALID_VALUE`.
- Fitness reports: `startedAt` after `endedAt`, or `endedAt` after `issuedAt`, makes the report
  body invalid (`INVALID_TIME`, off-specification#33). Before, only the evaluation's admission step
  checked this order; it now checks only that `issuedAt` is not after `evaluatedAt`.
- Conformance adapter, `validate`: a violation without a reason code of its own (JSON syntax,
  duplicate member, URI, …) is reported as `INVALID_VALUE` for every object type, instead of
  `INVALID_REQUEST`, `INVALID_PROFILE` or `POLICY_UNAVAILABLE` by type (off-specification#31).
- Conformance adapter, `evaluate`: for a request that is invalid but has a valid `evaluatedAt`,
  the decision's `decidedAt` is that `evaluatedAt`, so it never precedes it (§11).

## [0.1.0] - 2026-11-29

The first release: the OFF core of specification `0.3-draft`, without extensions. Objects that
declare an extension are rejected with `UNSUPPORTED_EXTENSION`.

### Added
- Strict JSON parsing, typed OFF values with exact decimal comparison, and timestamps.
- The data model with validation of every specification rule and lossless round trips:
  shared types, fitness reports and report credentials, fitness profiles, assertion
  definitions, trust policies, evaluation requests and fitness decisions.
- RFC 8785 JCS canonicalisation, SHA-256 artifact digests, `ArtifactRef`, and artifact
  resolvers (in-memory, local directory with index, content-addressed directory).
- Report credentials (VC 2.0 payload, ES256 JWS) through a pluggable `Signer`, and strict
  verification with keys taken only from the trust policy.
- Generic checks of assertion definitions and a plug-in interface for definition semantics.
- Trust policy matching and the combination of profile and policy evidence constraints.
- The specification's evaluation procedure as a deterministic function, from an evaluation
  request to a fitness decision with complete traces.
- Producer helpers for reports, requests and profiles, including a pre-flight check.
- The specification's worked examples and guides as end-to-end tests.
- The conformance adapter for `off-conformance`, also as a runnable JAR with all dependencies
  (classifier `all`).
- Release setup: artifacts on Maven Central with sources, javadoc, GPG signatures, CycloneDX
  SBOMs and build provenance attestations; GitHub Releases with `SHA256SUMS`.
