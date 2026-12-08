# PROJ-14: Release to Maven Central

**Status:** Planned
**Created:** 2026-11-29
**Revised:** 2026-12-08 by PROJ-17 (release on the shared release component of factory-pipelines); changed items are marked

## Dependencies
- PROJ-12 (examples as end-to-end tests) and with it the complete OFF core (PROJ-3 to PROJ-10, PROJ-15, PROJ-16); PROJ-11 and PROJ-13 for a complete first release. The release workflow can be built and dry-run tested earlier, but the first real release follows the merge of PROJ-11 to PROJ-13.
- PROJ-2 (CI, reproducibility check, SHA-pinned actions).
- `docs/operations.md` sections 3, 6, 8, 10 and 11 (signing key split, secrets, Central rules, runbook, one-time steps).

## Prerequisites (human)
The factory builds and tests everything in dry-run mode; only the real release needs these. It asks in its issue if one of them is needed and not ticked.
- [x] Central Portal account; namespace `org.open-fitness-framework` verified by a DNS TXT record on `open-fitness-framework.org`
- [x] GPG release key: primary key (certify only) in the offline copy (`docs/operations.md` section 3), a signing subkey for CI; public key published on `keys.openpgp.org` and `keyserver.ubuntu.com`
- [x] GitHub environment `release`: required reviewer (the maintainer), deployment only from tags `v*`, secrets `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN`, `GPG_PRIVATE_KEY` (signing subkey only), `GPG_PASSPHRASE`
- [x] Central Portal user token created for the account and stored as the two `MAVEN_CENTRAL_*` secrets
- [ ] Tag ruleset for `refs/tags/v*` with "Restrict updates" and "Restrict deletions", without bypass; the first job warns without it _(changed by PROJ-17)_
- [ ] Optional: a GitHub App with `contents: write` and `pull-requests: write`, its secrets `RELEASE_APP_CLIENT_ID` and `RELEASE_APP_PRIVATE_KEY` as organisation or repository secrets, for AC-12 _(changed by PROJ-17)_

## User Stories
- As a developer of the OFE, OFC or OVA, or a third-party implementer, I want to add `org.open-fitness-framework:off-core` from Maven Central with sources and javadoc, so that I can use the reference implementation like any other library.
- As the `off-conformance` suite I want to run the conformance adapter straight from Maven Central or a GitHub Release with `java -jar`, so that testing off-core needs no build.
- As the maintainer I want a release to be one tag plus one approval, with every check automatic and nothing published without my approval, so that releases are safe and repeatable.
- As a security-conscious integrator I want signatures, checksums, an SBOM and a build provenance attestation for every artifact, so that I can verify what I integrate.

## Out of Scope
- Creating the Central account, the namespace verification, the GPG key or the environment (human, see Prerequisites).
- Automatic version bumps on every merge, release trains, snapshot publishing; pre-release versions other than the publish rehearsal `-rc.N`, which Central only validates and drops, with a GitHub pre-release (PROJ-17 AC-14). _(changed by PROJ-17)_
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
- [ ] AC-6: Given the release preparation, then a helper script (`scripts/release/prepare`, running the component's preparation) turns the entries under `## [Unreleased]` in `CHANGELOG.md` into the section `## [X.Y.Z] - <date>` (or dates an existing `## [X.Y.Z]`), sets the version in all POMs (e.g. `0.1.0-SNAPSHOT` → `0.1.0`) and `project.build.outputTimestamp` to the date, and fails without changing anything if the version is not `MAJOR.MINOR.PATCH` or there is nothing to release; the change goes to `main` through a normal pull request. _(changed by PROJ-17)_
- [ ] AC-7: Given a tag `vX.Y.Z` pushed on a commit of `main`, then the release workflow starts; a tag `vX.Y.Z-rc.N` on such a commit starts a publish rehearsal (PROJ-17 AC-14); every other tag starts the workflow too, and tags of another form or on commits not reachable from `main` fail in its first job, before any build. _(changed by PROJ-17)_
- [ ] AC-8: Given a release run, then before any upload it checks, and fails with a clear message otherwise: before anything is built, that the version is published neither on Maven Central nor as a GitHub Release and that the environment `release` exists with a required reviewer; then the tag version equals the version in every POM and has no `-SNAPSHOT`; `CHANGELOG.md` has a section for the version; `./mvnw -B verify` passes on Java 21 and 25; a second build is byte-identical for every JAR (the release component's comparison; PROJ-2's check stays in CI); the deposited Central artifacts meet AC-1 to AC-3 and AC-5. _(changed by PROJ-17)_
- [ ] AC-9: Given the checks pass, then the job that signs and uploads runs in the GitHub environment `release` and waits for the required approval; without approval nothing is signed with the release key and nothing is uploaded. After the approval a preflight checks, before anything is uploaded, that the tag still points at the built commit, the format of the `MAVEN_CENTRAL_*` secrets (two secrets, not `name:password`), the Central login, and the signing key with a test signature using `GPG_PASSPHRASE`, and reports all problems together. _(changed by PROJ-17)_
- [ ] AC-10: Given approval, then exactly the artifacts that the checks built and deposited (nothing is rebuilt after the approval) are signed with the signing subkey from `GPG_PRIVATE_KEY`, assembled into one Central Portal bundle and uploaded with publishing type "automatic"; the workflow waits until the portal reports the deployment published and fails with the portal's messages if validation fails (nothing is published then). _(changed by PROJ-17)_
- [ ] AC-11: Given a successful publication, then a GitHub Release for the tag is created with the version's `CHANGELOG.md` section, the Central coordinates and the verification commands as notes, the runnable adapter JAR and a `SHA256SUMS` file covering the attached files (the runnable adapter JAR). _(changed by PROJ-17)_
- [ ] AC-12: Given a successful publication, then a pull request is opened that sets all POMs to the next patch `-SNAPSHOT` version (e.g. `0.1.1-SNAPSHOT`) and adds an empty "Unreleased" section to `CHANGELOG.md`. With the GitHub App secrets it is opened with the App's token, so that its checks start; without them it is opened with the workflow token and says to close and reopen it. _(changed by PROJ-17)_
- [ ] AC-13: Given every published JAR and the runnable adapter JAR, then a GitHub artifact attestation (build provenance) is created, so that `gh attestation verify <jar> --repo open-fitness-framework/off-core --signer-repo thorsten-reitz/factory-pipelines` succeeds (the component's reusable workflow signs it; for 0.1.0 without `--signer-repo`). _(changed by PROJ-17)_

### Dry run (factory, PRs)
- [ ] AC-14: Given the workflow triggered manually with `dry-run: true` and a version, or the same steps run locally with the component's `release.py`, then all steps of AC-1 to AC-3, AC-5 and AC-8 that do not need a tag run, signing uses a GPG key generated for the run (never committed, never the release key), and no secret of the `release` environment is accessed and nothing is uploaded. _(changed by PROJ-17)_
- [ ] AC-15: Given a dry run, then the assembled bundle is checked locally against the Central rules (every artifact with `.asc`, `.md5`, `.sha1`; POM metadata of AC-3; sources and javadoc present; SBOM present) and kept as a workflow artifact for 14 days, together with the deposited unsigned artifacts and the GitHub Release files. _(changed by PROJ-17)_
- [ ] AC-16: Given a pull request that changes the release workflow, its configuration `.factory/release.json`, its scripts or POM packaging, then CI runs the dry run. _(changed by PROJ-17)_
- [ ] AC-17: Given the release workflow, then third-party actions are pinned to commit SHAs (factory-pipelines, the maintainer's own, is called by its release tag), `actionlint` passes (PROJ-2 `workflows` check), and secrets are read only in the component's publish stage, which is bound to the `release` environment; `release.yml` passes them by name, never with `secrets: inherit`, which passes nothing to a reusable workflow of another owner. _(changed by PROJ-17)_

### Documentation
- [ ] AC-18: Given `CHANGELOG.md`, then it exists with a section for `0.1.0` (the OFF core of `0.3-draft`, no extensions) and an "Unreleased" section, in Keep a Changelog form.
- [ ] AC-19: Given `README.md`, then it shows the Maven and Gradle coordinates of `off-core`, how to run the adapter from Maven Central, and how to verify a release (GPG signature, `SHA256SUMS`, `gh attestation verify`).
- [ ] AC-20: Given `docs/operations.md`, then its release runbook (section 10) describes the flow of AC-6 to AC-12, the dry run and the rehearsal, and refers to the component's `java-release/README.md` for the general flow; the factory does not change this file beyond section 10, and does not change any `spec.md`. _(changed by PROJ-17)_

## Edge Cases
- EC-1: Tag `v0.1.0` but POM version `0.1.0-SNAPSHOT` → fails at AC-8, nothing uploaded.
- EC-2: Tag pushed on a branch other than `main`, or a tag `v1.2` or `v1.2.3-beta.1` → fails at AC-7; `v1.2.3-rc.1` is a rehearsal (PROJ-17). _(changed by PROJ-17)_
- EC-3: Approval not given within the environment's timeout → workflow ends, nothing uploaded; re-run is possible.
- EC-4: Central Portal rejects the bundle (e.g. missing javadoc) → workflow fails with the portal's messages and nothing is published. Tags cannot be deleted (ruleset "[tf] Prevent tag deletion"), so the fix is released as the next patch version.
- EC-5: A new run for a published version → its first job stops before any build. After a failure after the approval, "Re-run failed jobs" in the same run skips what is already published (Central, an existing GitHub Release) and replaces a draft release of the failed attempt; never a second GitHub Release. _(changed by PROJ-17)_
- EC-6: The signing key in `GPG_PRIVATE_KEY` is not a subkey → the preflight logs a warning naming the key's fingerprint; the runbook says only the signing subkey belongs in CI. _(changed by PROJ-17)_

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/operations.md`. Since PROJ-17 `.github/workflows/release.yml` calls the two stages of the release component of factory-pipelines (`java-release-build.yml`, `java-release-publish.yml`), configured in `.factory/release.json`; the adapter `info` check `scripts/release/check-adapter-info` stays project code. Before, the workflow was project-owned, like `ci.yml`. _(changed by PROJ-17)_
- No secret values in the repository; only the secret names of `docs/operations.md` section 6.

## Open Questions
- [ ] _none_

## Product Decisions
- Published: `off-parent`, `off-core` and `off-conformance-adapter` with sources, javadoc, signatures and checksums; the adapter also as runnable JAR (classifier `all`); additionally a GitHub Release with notes, the runnable JAR and `SHA256SUMS`. First version `0.1.0`; `0.x` while the specification is a draft (2026-11-29).
- Flow: version and changelog by pull request, tag `vX.Y.Z` on `main`, automatic checks, approval in the `release` environment, upload with automatic publishing after the portal's validation, GitHub Release, follow-up pull request to the next `-SNAPSHOT` (2026-11-29).
- The factory builds and tests the workflow in dry-run mode with a throwaway GPG key; only the real upload is untestable for it, and the first real release is the maintainer's step after the human prerequisites (2026-11-29).
- CycloneDX SBOMs are published with every module, and GitHub artifact attestations (build provenance) are created for every JAR (2026-11-29).
- PROJ-17 moves the release onto the shared release component of factory-pipelines v0.4.0, so that fixes made there reach every OFF project; what goes to Maven Central is unchanged. Changed with it: preparation from `## [Unreleased]` (AC-6), publish rehearsals on `-rc.N` tags (AC-7, EC-2, Out of Scope), the checks before the build (AC-8), the preflight (AC-9), signing after the approval from the checked files instead of a rebuild (AC-10), `SHA256SUMS` over the attached files only and richer notes (AC-11), the next-snapshot pull request through a GitHub App (AC-12), attestations signed by the component (AC-13), the dry run (AC-14 to AC-16), the permissions and secrets (AC-17), the runbook (AC-20), re-runs (EC-5) and the subkey warning (EC-6) (2026-12-08).
