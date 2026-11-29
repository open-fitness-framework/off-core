# QA report: PROJ-14 Release to Maven Central (#66)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-29 · **Round 2** after the acceptance review, rebased onto `main` with PROJ-13 (#68) · **Commit:** `6b8cc3c` (plus this report)

## Result
**Ready for production:** Yes. The dry run passes with the strict `info` check (Java 21 locally; Java 21 and 25 in CI).
- Acceptance criteria: 20 of 20 met
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (three found and fixed in round 2, see Bugs)
- Not testable in the factory: the real upload, the approval in `release`, attestations and the GitHub Release (AC-9 to AC-13). Checked by reading the workflow, by `actionlint` and with a fake Central Portal (unit tests).

## How it was tested
- `scripts/release/dry-run` locally (Java 21): set the version to 0.1.0, check version and CHANGELOG, `./mvnw -B verify`, JAR checks, reproducibility check, sign with a throwaway key, build and check the bundle **with signature verification**. Result: `bundle OK: 16 files, each with .asc, .md5, .sha1`, nothing uploaded.
- All checks from `.factory/setup.json` (`.github/scripts/run-checks`), including the new check `release-scripts` (38 unit tests): all green.
- Round 2: the runnable JAR taken from the dry-run bundle, run in an empty folder with Java 21: `java -jar off-conformance-adapter-0.1.0-all.jar info --out info.json` → exit 0, nothing on stdout, `"version":"0.1.0"`; manifest `Implementation-Version: 0.1.0`.

## Acceptance criteria
- ✅ AC-1: The bundle contains `off-parent` (POM), `off-core` (JAR, sources, javadoc), `off-conformance-adapter` (JAR, sources, javadoc, `-all.jar`), each with `.asc` (verified with gpg), `.md5` and `.sha1` (values checked).
- ✅ AC-2: Every module (including off-parent) has `-cyclonedx.json` and `-cyclonedx.xml`. The bundle check compares the SBOM components with `dependency:list -DincludeScope=runtime`: identical (off-core: jspecify, json-schema-validator, itu, jackson-databind/-core/-annotations, slf4j-api; no test libraries).
- ✅ AC-3: The bundle check confirms name, description, URL, Apache-2.0, developers, SCM, issue management (own or inherited from off-parent) and no SNAPSHOT in every POM. Negative cases covered by unit tests.
- ✅ AC-4: `check-jars` runs `java -jar …-all.jar info --out <file>` and fails unless it exits 0, writes nothing to stdout and reports the release version. The check is strict in every mode (no option to soften it, unit test); it runs in the local dry run and in the `checks` matrix on Java 21 and 25. Local dry run: `off-conformance-adapter-0.1.0-all.jar: info reports version 0.1.0`.
- ✅ AC-5: Every JAR (main, sources, javadoc, all) contains `META-INF/LICENSE` (Apache-2.0) and `Implementation-Version` = release version (checked by check-jars and check-bundle). `info` reports the same version (0.1.0 in the dry run, checked by check-jars).
- ✅ AC-6: `scripts/release/prepare X.Y.Z` sets all POMs plus `outputTimestamp`, dates the CHANGELOG heading and fails without a section, before changing anything (unit tests). The change goes through a PR (runbook).
- ✅ AC-7: `resolve-mode` (first job, before any build): only `v<major>.<minor>.<patch>` on a commit reachable from `origin/main`. Unit tests with a git repo: tag on main OK; tag on another branch, `v0.1`, `v0.1.0-rc1`, `v01.0.0`, `0.1.0` fail.
- ✅ AC-8: The `checks` job (Java 21 + 25) runs check-version (tag = POMs, no SNAPSHOT, CHANGELOG), `./mvnw -B verify`, JAR checks and (21) `check-reproducible`; `publish` depends on it.
- ✅ AC-9: `publish` is the only job with `environment: release` and depends on `checks`; signing and upload happen only there (read in the workflow).
- ✅ AC-10: Subkey from `GPG_PRIVATE_KEY` → bundle → check → `upload-bundle` with `publishingType=AUTOMATIC`, waits until PUBLISHING/PUBLISHED, on FAILED prints the portal's messages and exits 1. Tested against a fake portal (unit tests); never against the real portal.
- ✅ AC-11: `github-release` job: notes from `changelog-section`, all JAR and `SHA256SUMS` over all release JARs (read in the workflow).
- ✅ AC-12: `next-snapshot` (unit tests: 0.1.0 → 0.1.1-SNAPSHOT, Unreleased section) plus a job that opens the PR.
- ✅ AC-13: `actions/attest-build-provenance` over `dist/*.jar` (all published JARs plus the all JAR), with `id-token: write` and `attestations: write` (read in the workflow).
- ✅ AC-14: Dry run locally and as `workflow_dispatch` with `dry-run: true`: same steps, throwaway key from `throwaway-gpg` (temporary GPG home, deleted), no `secrets.` outside `publish`, no upload (the plugin has `skipUpload` fixed to true, `upload-bundle` exists only in `publish`).
- ✅ AC-15: `check-bundle` checks against the Central rules; the `dry-run` job keeps the bundle as an artifact (14 days).
- ✅ AC-16: `pull_request` with paths `release.yml`, `scripts/release/**`, `**/pom.xml`, `.mvn/**`. This PR triggers it itself.
- ✅ AC-17: All actions pinned to commit SHAs, `actionlint` green, `secrets.` only in the job `publish` (checked with grep).
- ✅ AC-18: `CHANGELOG.md` in Keep a Changelog form with "Unreleased" and "0.1.0".
- ✅ AC-19: README: Maven/Gradle coordinates, running the adapter from Maven Central, verifying a release (GPG, `SHA256SUMS`, `gh attestation verify`).
- ✅ AC-20: `docs/operations.md` changes only in section 10 (release runbook with steps 1–8, dry run, subkey replacement); no `spec.md` changed.

## Edge cases
- ✅ EC-1: Tag v0.1.0 with POMs at 0.1.0-SNAPSHOT → check-version fails (unit test), before the approval.
- ✅ EC-2: Tag not on main → resolve-mode fails (unit test).
- ✅ EC-3: Approval not given → `publish` does not run; documented in the runbook (re-run). Not testable in the factory.
- ✅ EC-4: Portal FAILED → exit 1 with the portal's messages (unit test with the fake portal).
- ✅ EC-5: "already exists" → exit 1 (unit test); the GitHub Release job also refuses an existing release.
- ✅ EC-6: `import-signing-key` warns with the fingerprint when the primary key is included; subkey-only without a warning (unit tests with real gpg keys).

## Bugs
None open. Fixed during the build: LICENSE was missing from the javadoc JAR (found by the bundle check).
Fixed in round 2 (found by the dry run after rebasing onto PROJ-13):
- The root POM declared `maven-shade-plugin` twice in `pluginManagement` (PROJ-13 and PROJ-14) → Maven refused to build. One declaration kept.
- The adapter's expected decision (`expected/evaluate-appendix-a.json`) contained the evaluator version `0.1.0-SNAPSHOT`, so `verify` failed at any release version (and would fail again after the next-snapshot PR). The file now holds the placeholder `@project.version@`, which the test helper replaces with the version of the build.
- The CI dry run failed in `build-bundle`: it builds without tests, and the adapter's coverage gate from PROJ-13 (80 % lines) then saw an empty run (0 %). The bundle build now skips JaCoCo together with the tests; tests and coverage gates run in the checks before (verify on 21 and 25). Reproduced in a clean tree before and after the fix.
Fixed from the acceptance review round 1: B-1 (info check, see AC-4) and B-2 (no Python bytecode in the branch any more; the rebase removed it from history).

## Security
- Secrets only in `publish` (environment `release`, approval, tags `v*`), each limited to the step that needs it; the GPG home is deleted at the end.
- Workflow inputs only through `env`, never interpolated into `run`; the version is checked against a regex before use.
- PR dry runs have `contents: read` and no secrets; the throwaway key never leaves the run.
- No secret values in the repo.

## Automated tests
- Unit: `scripts/release/tests/test_release_scripts.py` (38 tests: set-version, check-version, prepare, changelog-section, next-snapshot, resolve-mode, upload-bundle with a fake portal, import-signing-key, check-bundle, check-jars with a fake adapter JAR: correct version passes, `info` failure and wrong version fail). Runs as the check `release-scripts`.
- End to end: `scripts/release/dry-run` (local) and the `dry-run` job in CI.

## Screenshots
None (no UI).
