# PROJ-17: Release on the Shared Release Component

**Status:** Planned
**Created:** 2026-12-08

## Dependencies
- PROJ-14 (release to Maven Central: published artifacts, flow, runbook; its spec is amended by this feature)
- PROJ-13 (conformance adapter: the `info` command checked before every release)
- PROJ-2 (CI, `actionlint`, the reproducibility check that stays in CI)
- External: the release component `java-release` of factory-pipelines **v0.4.0** (wrapper `.github/workflows/java-release.yml`, `schema/release.schema.json`, `templates/java-release.yml`, `templates/java-release-prepare.sh`; docs `java-release/README.md`, plan `java-release/MIGRATION-OFF.md`, section "off-core")

## Prerequisites (human)
Needed before the first rehearsal after the merge, not for building this feature (the pull request's dry run needs none of them):
- [ ] Tag ruleset: target tags `refs/tags/v*`, "Restrict updates" and "Restrict deletions", **no bypass** (Settings → Rules → Rulesets). Today's "[tf] Prevent tag deletion" may not restrict updates; without a complete ruleset the first job only warns.
- [ ] Optional, for the next-snapshot pull request: a GitHub App of the organisation with `contents: write` and `pull-requests: write`, installed for this repository, and the secrets `RELEASE_APP_CLIENT_ID` and `RELEASE_APP_PRIVATE_KEY` as organisation or repository secrets (not in the environment `release`). Without them the pull request is opened with the workflow token as today.
- The environment `release` stays as it is: required reviewer, deployments only from tags `v*`, secrets `GPG_PRIVATE_KEY` (signing subkey only), `GPG_PASSPHRASE`, `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN`.

## User Stories
- As the maintainer I want off-core's release to run on the release component shared by the OFF projects so that a fix made there reaches every project, and this repository keeps only what is its own: the check of the conformance adapter's `info` command.
- As the maintainer I want the Central bundle signed after my approval from exactly the files the checks built and verified, not from a second build, so that what I approve is what gets published.
- As the maintainer I want a preflight right after the approval that checks the secrets, the signing key with its passphrase and the Central login before anything is uploaded, so that a wrong secret fails early and completely instead of halfway through a release.
- As the maintainer I want a publish rehearsal on a tag `vX.Y.Z-rc.N`, in which the Central Portal validates the signed bundle and the component then drops it, so that the environment, the secrets and the key are proven before the next real version without publishing anything to Central.
- As a user of off-core on Maven Central or of the adapter from the GitHub Release I want the published coordinates, files, signatures, SBOMs and attestations unchanged so that nothing changes for me.

## Out of Scope
- Changes to the component itself; problems found in it become issues or pull requests in factory-pipelines
- A container image, further release files (`assets`), a gate between the build and the publish stage: off-core has none of them
- The component's own log and summary texts, which are German (factory-pipelines convention); the texts it writes into this repository (release notes, snapshot pull request) are English
- A `release-config` check in `.factory/setup.json`: the dry run validates `.factory/release.json` on every pull request that changes it
- Removing PROJ-2's reproducibility check from CI (`.github/scripts/check-reproducible` stays)
- `ci.yml`, `conformance.yml` and the move to factory-pipelines' `delivery.yml`
- The human prerequisites above, and cutting any tag: the rehearsal `v0.1.1-rc.1` (or the next version) after the merge is the maintainer's call
- off-catalogue and off-engine, which move onto the component in their own features

## Acceptance Criteria

**Release workflow**
- [ ] AC-1: Given `.github/workflows/release.yml`, then it follows `templates/java-release.yml` of factory-pipelines v0.4.0: one job that calls `thorsten-reitz/factory-pipelines/.github/workflows/java-release.yml@v0.4.0` with the inputs `dry-run` (only for a manual run) and `version` and with `secrets: inherit`; there is no gate between the build and the publish stage. Its comments are English.
- [ ] AC-2: Given the workflow, then it starts on every tag (so that a wrong tag form fails visibly), on a manual run with the inputs `dry-run` (default on) and `version`, and on pull requests that change `.github/workflows/release.yml`, `.factory/release.json`, `scripts/release/**`, a `pom.xml` or `.mvn/**`; a pull request that changes only `CHANGELOG.md` or documentation does not start it. A newer push to a pull request cancels its running dry run; releases and manual runs always finish.
- [ ] AC-3: Given the workflow, then the default permission is `contents: read`, and the job calling the component gets exactly `contents: write`, `packages: write`, `attestations: write`, `id-token: write`, `pull-requests: write` and `actions: read` (the template's set; the component's stages take less where they need less). `actionlint` passes (PROJ-2 `workflows` check).

**Configuration**
- [ ] AC-4: Given `.factory/release.json`, then it is valid against `schema/release.schema.json` of factory-pipelines v0.4.0 and configures: name `off-core`; checks on Java 21 and 25; the own check `scripts/release/check-adapter-info "$VERSION"`; Maven Central with namespace `org.open-fitness-framework` and exactly the modules `off-parent` (packaging `pom`), `off-core` and `off-conformance-adapter` with the additional classifier `all`; the runnable JAR `off-conformance-adapter/target/off-conformance-adapter-X.Y.Z-all.jar`, attached to the GitHub Release as `off-conformance-adapter-X.Y.Z-all.jar` (the name of today); the snapshot commit message `chore(PROJ-14): prepare the next development version {next}`. Everything else keeps the component's defaults (environment `release`, `CHANGELOG.md`, `./mvnw -B verify`, a reproducible second build of all modules, SBOM and LICENSE checks, license Apache-2.0).

**Checks before the approval**
- [ ] AC-5: Given a tag `vX.Y.Z`, then before anything is built the first job checks the tag form, that the tag's commit is on `main`, that `X.Y.Z` is published neither as a GitHub Release nor on Maven Central, and that the environment `release` exists with a required reviewer; any failure ends the run there.
- [ ] AC-6: Given the build stage, then on Java 21 and 25 it checks: `X.Y.Z` in every POM, no `-SNAPSHOT` version or dependency, a `CHANGELOG.md` section for the version; `./mvnw -B verify`; `Implementation-Version` = `X.Y.Z` in the JARs of `off-core` and `off-conformance-adapter` (including `-all`) and a `Main-Class` in the runnable JAR; `scripts/release/check-adapter-info`. On Java 21 additionally: a second build in a copy whose JARs are byte-identical to the first and include every published JAR; the Central artifacts deposited without signatures (exactly the three modules with sources, javadoc and CycloneDX SBOMs, `META-INF/LICENSE` in every JAR, the POM metadata of PROJ-14 AC-3) and checked; the bundle signed with a throwaway key and checked. Any failure stops the run before the approval, and nothing is signed with the release key or published.
- [ ] AC-7: Given `scripts/release/check-adapter-info <version>`, then it runs `java -jar off-conformance-adapter/target/off-conformance-adapter-<version>-all.jar info --out <temporary file>` and passes only if the command exits 0, writes nothing to stdout and the file holds a JSON result whose `version` is `<version>`; otherwise it exits non-zero and names the problem. Its messages and GitHub annotations go only to stderr, and its own stdout stays empty in every case, also with `GITHUB_ACTIONS=true`. Unit tests cover a passing JAR, a failing `info`, another version, output on stdout, a missing JAR, and the empty stdout.

**Publishing after the approval**
- [ ] AC-8: Given the build stage passed on a tag, then the publish stage runs in the environment `release` and waits for the required approval; without approval nothing is signed with the release key and nothing is uploaded.
- [ ] AC-9: Given the approval, then before anything is uploaded a preflight checks, and reports all problems together: the tag still points at the built commit; `MAVEN_CENTRAL_USERNAME` and `MAVEN_CENTRAL_TOKEN` are set, without surrounding or inner whitespace and without `:` (two secrets, not `name:password` in one); the login to the Central Portal works; `GPG_PRIVATE_KEY` imports and a test signature with `GPG_PASSPHRASE` succeeds. If the secret holds the primary key, a warning names the key's fingerprint. If any check fails, nothing is published.
- [ ] AC-10: Given the preflight passed, then the publish stage signs exactly the files the build stage deposited (nothing is rebuilt) with the signing subkey, checks the bundle, uploads it to the Central Portal with automatic publishing and waits until the portal reports it published; if validation fails, the run fails with the portal's messages and nothing is published.
- [ ] AC-11: Given a release `X.Y.Z`, then Maven Central receives what PROJ-14 AC-1 to AC-3 and AC-5 describe, unchanged: `off-parent` (POM), `off-core` (JAR, sources, javadoc) and `off-conformance-adapter` (JAR, sources, javadoc, `-all`), each module with its CycloneDX SBOM (JSON and XML), every file with an `.asc` signature of the CI signing subkey and `.md5`/`.sha1` checksums.
- [ ] AC-12: Given a successful publication, then a build provenance attestation exists for every JAR uploaded to Central and for the runnable adapter JAR (`gh attestation verify <jar> --repo open-fitness-framework/off-core` succeeds), and the GitHub Release `vX.Y.Z` is created with the title `off-core X.Y.Z`, the version's `CHANGELOG.md` section, the Central coordinates and the verification commands as notes, and exactly the files `off-conformance-adapter-X.Y.Z-all.jar` and `SHA256SUMS` over that file.
- [ ] AC-13: Given the GitHub Release, then a pull request from the branch `release/next-snapshot-X.Y.Z` sets every POM to `X.Y.(Z+1)-SNAPSHOT` and adds an empty `## [Unreleased]` section to `CHANGELOG.md`, with the commit message and title `chore(PROJ-14): prepare the next development version X.Y.(Z+1)-SNAPSHOT`. With the GitHub App secrets its checks start on their own; without them it is opened with the workflow token and its description says to close and reopen it.

**Rehearsal and other tags**
- [ ] AC-14: Given a tag `vX.Y.Z-rc.N` on a commit of `main`, then the run is a rehearsal of version `X.Y.Z-rc.N`: the same checks as a release (a missing `CHANGELOG.md` section is only a warning) and the same approval and preflight; the signed bundle is uploaded to the Central Portal for validation only (user-managed publishing), the run waits until the portal reports it validated and then drops the deployment, so nothing is published on Maven Central; the GitHub Release `vX.Y.Z-rc.N` is created as a pre-release marked as a rehearsal with the adapter JAR and `SHA256SUMS`; the next-snapshot change is computed and shown in the summary, but no branch or pull request is pushed. The pre-release stays.
- [ ] AC-15: Given any other tag form (`v1.2`, `1.2.3`, `v1.2.3-beta.1`) or a tag on a commit not on `main`, then the run fails in its first job, before anything is built.

**Dry run**
- [ ] AC-16: Given a pull request of AC-2 or a manual run with `dry-run` on, then only the build stage runs, with the POM version without `-SNAPSHOT` (or the input `version`): every check of AC-6, the Central bundle signed with a throwaway key and checked, the GitHub Release files with `SHA256SUMS`; no secret of the environment `release` is read and nothing is uploaded or published. The deposited Central artifacts, the release files and the dry-run bundle are kept as workflow artifacts for 14 days, and the run summary previews the release notes and files.

**Repository content**
- [ ] AC-17: Given `scripts/release/`, then it contains only `prepare`, `check-adapter-info` and the tests of `check-adapter-info`; `build-bundle`, `changelog-section`, `check-bundle`, `check-jars`, `check-version`, `dry-run`, `import-signing-key`, `next-snapshot`, `release_lib.py`, `resolve-mode`, `set-version`, `throwaway-gpg`, `upload-bundle` and their tests are removed, and no file of the repository refers to a removed script, except the historical records `features/PROJ-14-*/design.md` and `qa-report.md`. The `release-scripts` check in `.factory/setup.json` runs the remaining tests.
- [ ] AC-18: Given `scripts/release/prepare X.Y.Z [--date YYYY-MM-DD]` on a branch, then it runs the component's preparation at exactly the factory-pipelines version that `release.yml` calls: `## [Unreleased]` with entries becomes `## [X.Y.Z] - <date>` (or an existing `## [X.Y.Z]` gets the date), every POM gets `X.Y.Z` and `project.build.outputTimestamp` the date. It fails without changing anything if the version is not `MAJOR.MINOR.PATCH` or there is nothing to release. Its comments and messages are English.
- [ ] AC-19: Given the root `pom.xml`, then the profile `release` no longer contains `maven-gpg-plugin` or `central-publishing-maven-plugin`, and their version properties are gone; `maven-source-plugin`, `maven-javadoc-plugin` (with `META-INF/LICENSE` in the javadoc JAR) and `cyclonedx-maven-plugin` (JSON and XML, runtime dependencies only) stay. `./mvnw -B -Prelease -DskipTests deploy` with a file repository as `altDeploymentRepository` deposits exactly the three modules with sources, javadoc and SBOMs.
- [ ] AC-20: Given `.github/scripts/check-reproducible`, then it stays the PROJ-2 `reproducible` check in `.factory/setup.json` and runs in CI as before; `release.yml` no longer calls it.

**Documentation**
- [ ] AC-21: Given `docs/operations.md`, then the runbook "Release" refers to `java-release/README.md` of factory-pipelines v0.4.0 for the general flow and describes only what is specific to off-core: what a release publishes; the adapter `info` check; preparing with `scripts/release/prepare`; a **rehearsal** `vX.Y.Z-rc.N` before the next real release (Central validates the bundle and the component drops it); **"Re-run failed jobs"** in the same run after a failure after the approval (never "Re-run all jobs" or a new tag for the same version); the next-snapshot pull request (its checks start on their own once the GitHub App secrets exist; otherwise close and reopen it); never moving or deleting a tag; a dry run in CI and locally with the component's `release.py`. The one-time steps list the tag ruleset and the GitHub App; the deviation table names factory-pipelines v0.4.0 for `release.yml`; sections 1, 6 and 8 no longer describe the removed scripts or plugins.
- [ ] AC-22: Given `README.md`, section "Verifying a release", then it says that `SHA256SUMS` covers the files of the GitHub Release (the runnable adapter JAR), and that JARs from Maven Central are verified with their GPG signature and `gh attestation verify`.
- [ ] AC-23: Given `features/PROJ-14-release-maven-central/spec.md`, then the criteria whose behaviour changes are amended in place with their IDs kept, marked "changed by PROJ-17", and a dated product decision refers to PROJ-17: AC-6 (preparation from `## [Unreleased]` with the component), AC-7, EC-2 and Out of Scope (every tag starts the run; `vX.Y.Z-rc.N` is a rehearsal), AC-8 (checks before the build: version not yet published, environment; reproducibility by the component), AC-9 (preflight), AC-10 (signed after the approval from the build stage's files, not rebuilt; waits until published), AC-11 (`SHA256SUMS` over the attached files; notes with coordinates and verification commands), AC-12 (snapshot pull request with the GitHub App), AC-14 and AC-15 (dry run in the component; locally with `release.py`; artifact names), AC-16 (paths with `.factory/release.json`), AC-17 (secrets are referenced only in the component's publish stage, which is bound to the environment; the caller passes `secrets: inherit`), EC-5 (a published version stops the first job; "Re-run failed jobs" skips what is already published), EC-6 (warning from the preflight).
- [ ] AC-24: Given `CHANGELOG.md`, then `## [Unreleased]` lists this change.

**Proof on the pull request**
- [ ] AC-25: Given the pull request with this feature, then its CI is green and its release dry run is green: the checks on Java 21 and 25 including `check-adapter-info`, the reproducible second build, the deposited Central artifacts of exactly the three modules and the bundle signed with a throwaway key pass, and the run summary lists `off-conformance-adapter-0.1.1-all.jar` in `SHA256SUMS` (version from the POM without `-SNAPSHOT`).

## Edge Cases
- EC-1: The run fails after the approval (e.g. creating the GitHub Release) → "Re-run failed jobs" in the same run within 7 days and approve again: a version already published on Central is recognised and not uploaded again, an existing GitHub Release is skipped, a draft of the failed attempt is replaced. "Re-run all jobs" stops in the first job because the version is already (partly) published.
- EC-2: The Central Portal rejects the bundle → the run fails with the portal's messages and nothing is published; fix on `main` and release the next patch version. Tags are never moved or deleted.
- EC-3: A secret has the form `name:password`, a secret is missing, or the passphrase does not match the key → the preflight fails and lists every problem at once; nothing is uploaded. Fix the secret in the environment `release`, then "Re-run failed jobs".
- EC-4: A tag `vX.Y.Z` for a version already on Maven Central or with a GitHub Release → the first job stops before anything is built.
- EC-5: The adapter's `info` fails, writes to stdout or reports another version → `check-adapter-info` fails the build stage; nothing is published.
- EC-6: The approval is not given within the environment's wait time → the run ends, nothing is uploaded; "Re-run failed jobs" waits for a new approval.
- EC-7: The GitHub App secrets are missing → the next-snapshot pull request is opened with the workflow token and says to close and reopen it; this needs "Allow GitHub Actions to create and approve pull requests" (already on).
- EC-8: No tag ruleset, or one with a bypass → a warning in the first job; the run continues.
- EC-9: A dry run of a POM version without a `CHANGELOG.md` section (e.g. `0.1.1` while only `## [Unreleased]` exists) → a warning; the notes preview uses `## [Unreleased]`. A manual dry run with an explicit `version` and no section fails, as a release would.

## Technical Requirements (optional)
- The configuration follows the draft of `java-release/MIGRATION-OFF.md` (v0.4.0), section "off-core".
- `scripts/release/prepare` follows `templates/java-release-prepare.sh` of v0.4.0; only its comments and messages are translated.
- Bumping factory-pipelines later changes the version in `release.yml`; `scripts/release/prepare` follows it on its own.

## Open Questions
- [ ] _none_

## Product Decisions
- off-core's release moves onto the shared component of factory-pipelines v0.4.0, second of the OFF repositories after off-catalogue; it calls the wrapper `java-release.yml` because it has no gate (2026-12-08).
- `.github/scripts/check-reproducible` stays as the PROJ-2 check on every pull request, unlike the migration plan: it is a CI check here, not only a release script, and the release dry run runs only on pull requests that touch the release setup. In releases the component's own comparison of all JARs replaces it (2026-12-08).
- `SHA256SUMS` covers only the files attached to the GitHub Release (the runnable adapter JAR), as the component computes it, instead of all seven release JARs; JARs from Maven Central are verified with their GPG signature, Central's checksums and the provenance attestation (2026-12-08).
- No `release-config` check in `.factory/setup.json`: the release dry run validates `.factory/release.json` against the schema on every pull request that changes it (2026-12-08).
- Built in a session as one pull request, not through `/to-factory`: it is workflow and configuration work, and its proof is the release dry run on GitHub (2026-12-08).
- The snapshot commit keeps the scope `PROJ-14`, as today (2026-12-08).
- The rehearsal's GitHub pre-release stays, marked as a rehearsal, like off-catalogue's (2026-12-08).
