# PROJ-14: Release to Maven Central

**Status:** Planned
**Created:** 2026-11-29

## Dependencies
- PROJ-12 (examples as end-to-end tests) and with it the complete OFF core (PROJ-3 to PROJ-10, PROJ-15, PROJ-16); PROJ-11 and PROJ-13 for a complete first release. The release workflow can be built and dry-run tested earlier, but the first real release follows the merge of PROJ-11 to PROJ-13.
- PROJ-2 (CI, reproducibility check, SHA-pinned actions).
- `docs/operations.md` sections 3, 6, 8, 10 and 11 (signing key split, secrets, Central rules, runbook, one-time steps).

## Prerequisites (human)
The factory builds and tests everything in dry-run mode; only the real release needs these. It asks in its issue if one of them is needed and not ticked.
- [ ] Central Portal account; namespace `org.open-fitness-framework` verified by a DNS TXT record on `open-fitness-framework.org`
- [ ] GPG release key: primary key (certify only) in the offline copy (`docs/operations.md` section 3), a signing subkey for CI; public key published on `keys.openpgp.org` and `keyserver.ubuntu.com`
- [ ] GitHub environment `release`: required reviewer (the maintainer), deployment only from tags `v*`, secrets `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN`, `GPG_PRIVATE_KEY` (signing subkey only), `GPG_PASSPHRASE`
- [ ] Central Portal user token created for the account and stored as the two `MAVEN_CENTRAL_*` secrets

## User Stories
- As a developer of the OFE, OFC or OVA, or a third-party implementer, I want to add `org.open-fitness-framework:off-core` from Maven Central with sources and javadoc, so that I can use the reference implementation like any other library.
- As the `off-conformance` suite I want to run the conformance adapter straight from Maven Central or a GitHub Release with `java -jar`, so that testing off-core needs no build.
- As the maintainer I want a release to be one tag plus one approval, with every check automatic and nothing published without my approval, so that releases are safe and repeatable.
- As a security-conscious integrator I want signatures, checksums, an SBOM and a build provenance attestation for every artifact, so that I can verify what I integrate.

## Out of Scope
- Creating the Central account, the namespace verification, the GPG key or the environment (human, see Prerequisites).
- Automatic version bumps on every merge, release trains, snapshot publishing.
- Sigstore/cosign signatures in addition to GPG; third-party reproducibility certification.
- Publishing to other repositories (GitHub Packages, etc.).
- Release automation for `off-specification` or `off-conformance`.

## Acceptance Criteria

### Published artifacts
- [ ] AC-1: Given a release, then Maven Central receives `org.open-fitness-framework:off-parent` (POM), `off-core` (JAR, `-sources.jar`, `-javadoc.jar`) and `off-conformance-adapter` (JAR, `-sources.jar`, `-javadoc.jar` and a runnable JAR with all dependencies, classifier `all`), each with a GPG signature (`.asc`) and `.md5`/`.sha1` checksums.
- [ ] AC-2: Given each module, then a CycloneDX SBOM (JSON and XML, classifier `cyclonedx`) is published with it, listing exactly the module's runtime dependencies with versions.
- [ ] AC-3: Given every POM of a release, then it has name, description, URL, license (Apache-2.0), developers, SCM and issue management, and no `-SNAPSHOT` version or dependency.
- [ ] AC-4: Given the runnable adapter JAR, then `java -jar off-conformance-adapter-<version>-all.jar info --out <file>` writes the PROJ-13 `info` result with the release version and exits 0, on Java 21 and 25.
- [ ] AC-5: Given every JAR, then it contains `META-INF/LICENSE` (Apache-2.0) and a manifest with `Implementation-Version` equal to the release version; the version that the adapter's `info` reports equals it too.

### Release flow
- [ ] AC-6: Given the release preparation, then a helper script sets the version in all POMs (e.g. `0.1.0-SNAPSHOT` → `0.1.0`) and checks that `CHANGELOG.md` has a section for it; the change goes to `main` through a normal pull request.
- [ ] AC-7: Given a tag `vX.Y.Z` pushed on a commit of `main`, then the release workflow starts; tags not matching `v<major>.<minor>.<patch>` or on commits not reachable from `main` fail before any build.
- [ ] AC-8: Given a release run, then before any upload it checks, and fails with a clear message otherwise: the tag version equals the version in every POM and has no `-SNAPSHOT`; `CHANGELOG.md` has a section for the version; `./mvnw -B verify` passes on Java 21 and 25; the reproducibility check of PROJ-2 passes.
- [ ] AC-9: Given the checks pass, then the job that signs and uploads runs in the GitHub environment `release` and waits for the required approval; without approval nothing is signed with the release key and nothing is uploaded.
- [ ] AC-10: Given approval, then the artifacts are signed with the signing subkey from `GPG_PRIVATE_KEY`, assembled into one Central Portal bundle and uploaded with publishing type "automatic"; the workflow waits for the portal's validation result and fails with the portal's messages if validation fails (nothing is published then).
- [ ] AC-11: Given a successful publication, then a GitHub Release for the tag is created with the version's `CHANGELOG.md` section as notes, the runnable adapter JAR and a `SHA256SUMS` file covering all release JARs.
- [ ] AC-12: Given a successful publication, then a pull request is opened that sets all POMs to the next patch `-SNAPSHOT` version (e.g. `0.1.1-SNAPSHOT`) and adds an empty "Unreleased" section to `CHANGELOG.md`.
- [ ] AC-13: Given every published JAR and the runnable adapter JAR, then a GitHub artifact attestation (build provenance) is created, so that `gh attestation verify <jar> --repo open-fitness-framework/off-core` succeeds.

### Dry run (factory, PRs)
- [ ] AC-14: Given the workflow triggered manually with `dry-run: true` and a version, or the same steps run locally, then all steps of AC-1 to AC-3, AC-5 and AC-8 run, signing uses a GPG key generated for the run (never committed, never the release key), and no secret of the `release` environment is accessed and nothing is uploaded.
- [ ] AC-15: Given a dry run, then the assembled bundle is checked locally against the Central rules (every artifact with `.asc`, `.md5`, `.sha1`; POM metadata of AC-3; sources and javadoc present; SBOM present) and kept as a workflow artifact.
- [ ] AC-16: Given a pull request that changes the release workflow, its scripts or POM packaging, then CI runs the dry run.
- [ ] AC-17: Given the release workflow, then actions are pinned to commit SHAs, `actionlint` passes (PROJ-2 `workflows` check), and secrets are referenced only in the job bound to the `release` environment.

### Documentation
- [ ] AC-18: Given `CHANGELOG.md`, then it exists with a section for `0.1.0` (the OFF core of `0.3-draft`, no extensions) and an "Unreleased" section, in Keep a Changelog form.
- [ ] AC-19: Given `README.md`, then it shows the Maven and Gradle coordinates of `off-core`, how to run the adapter from Maven Central, and how to verify a release (GPG signature, `SHA256SUMS`, `gh attestation verify`).
- [ ] AC-20: Given `docs/operations.md`, then its release runbook (section 10) describes the flow of AC-6 to AC-12 and the dry run; the factory does not change this file beyond section 10, and does not change any `spec.md`.

## Edge Cases
- EC-1: Tag `v0.1.0` but POM version `0.1.0-SNAPSHOT` → fails at AC-8, nothing uploaded.
- EC-2: Tag pushed on a branch other than `main` → fails at AC-7.
- EC-3: Approval not given within the environment's timeout → workflow ends, nothing uploaded; re-run is possible.
- EC-4: Central Portal rejects the bundle (e.g. missing javadoc) → workflow fails with the portal's messages and nothing is published. Tags cannot be deleted (ruleset "[tf] Prevent tag deletion"), so the fix is released as the next patch version.
- EC-5: Re-running a successful release → the portal rejects an existing version; the workflow reports it and does not create a second GitHub Release.
- EC-6: The signing key in `GPG_PRIVATE_KEY` is not a subkey → the workflow logs a warning naming the key's fingerprint; the runbook says only the signing subkey belongs in CI.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/operations.md`; the workflow is project-owned (`.github/workflows/release.yml`), like `ci.yml`.
- No secret values in the repository; only the secret names of `docs/operations.md` section 6.

## Open Questions
- [ ] _none_

## Product Decisions
- Published: `off-parent`, `off-core` and `off-conformance-adapter` with sources, javadoc, signatures and checksums; the adapter also as runnable JAR (classifier `all`); additionally a GitHub Release with notes, the runnable JAR and `SHA256SUMS`. First version `0.1.0`; `0.x` while the specification is a draft (2026-11-29).
- Flow: version and changelog by pull request, tag `vX.Y.Z` on `main`, automatic checks, approval in the `release` environment, upload with automatic publishing after the portal's validation, GitHub Release, follow-up pull request to the next `-SNAPSHOT` (2026-11-29).
- The factory builds and tests the workflow in dry-run mode with a throwaway GPG key; only the real upload is untestable for it, and the first real release is the maintainer's step after the human prerequisites (2026-11-29).
- CycloneDX SBOMs are published with every module, and GitHub artifact attestations (build provenance) are created for every JAR (2026-11-29).
