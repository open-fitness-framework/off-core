# Operations: off-core

> Created by `/init` on 2026-11-28. Basis: the Software Factory operations conventions (`conventions/README.md` in the factory repo).
> **off-core is a Java library and is not deployed as a service.** It reaches its users as Maven artifacts on Maven Central. The service parts of the convention (environments, tiers, state, backup, health, observability, watchdog, flags) do not apply. Every deviation is listed under "Deviations" below with a reason.
> **Never put secret values here**, only their names.

## 1. Environments and placement

| Environment | Where | Trigger | Data |
|---|---|---|---|
| test | GitHub runner (CI only), Java 21 and 25 | every PR, push to `main` | test fixtures in `src/test/resources` (spec examples, guides, generated test keys) |
| conformance | GitHub runner (CI only), Java 21 | every PR, push to `main` | the pinned `off-conformance` release, downloaded from its GitHub Release and checked (section 8) |
| staging | – (none) | – | – |
| production | – (none). Releases go to **Maven Central** | release tag `v*` with approval on the GitHub environment `release` (PROJ-14) | – |

**Documentation-only changes** (every changed file is in `docs/**`, `features/**` or a `*.md` file in the repository root) skip the expensive work, decided 2026-12-05:
- `ci.yml` still starts both `Checks (Java …)` jobs, because they are required status checks; a workflow-level path filter would leave them pending and block the merge. Their first step (`.github/scripts/docs-only`) compares the change with the PR's base or the previous commit on `main`; for a documentation-only change, Java setup, cache, all checks and the JaCoCo upload are skipped and the jobs report success after a few seconds. Anything else in the diff, or a case the script cannot decide (new branch, missing base), runs everything.
- `conformance.yml` is not a required check and is skipped with a workflow-level `paths-ignore` for the same patterns.
- Safe because no build step or test reads these files: the `README.md` a test reads lies in `src/test/resources/keys/`, and the release-script tests use temporary copies of `CHANGELOG.md`. `release.yml` (tags) is not filtered.

Server provisioning: none. The domain `open-fitness-framework.org` is used for off-core only to verify the Maven Central namespace `org.open-fitness-framework` (DNS TXT record). Pointing it at a server is a matter for the components (OFE, OFC, OVA), not for off-core.

## 2. Orchestration tier

- **Tier:** none (not deployed as a service)
- **Reason:** off-core is a library. It runs inside the OFE, OFC, OVA and third-party tools, which bring their own operations.
- **Target tier later:** none.

No environment runs on the factory server, so no capacity calculation is needed.

## 3. State, backup and restore

**State:** none. off-core has no database, no volumes and no files of its own. `state` is empty and backup is disabled.

Checked runtime behaviour (no runtime state anywhere):
- `off-core` holds no caches across calls and no global mutable state (`docs/stack.md`). The local-directory and content-addressed resolvers only **read** files in a directory the caller names; they write nothing.
- The conformance adapter is a short-lived CLI process started by the `off-conformance` suite. It reads the case files and writes its result only to the `--out` file named by the runner (`docs/design-system.md`, PROJ-13). It is not a service and keeps nothing between runs.
- Build output (`target/`) and the local Maven repository are build-time files, not runtime state.

- **Source of truth:** the GitHub repository. Released artifacts are immutable on Maven Central.
- **Offline copy of the release signing key (GPG):** KeePass database of the maintainer, entry "off-core release GPG" (primary key, revocation certificate, passphrase); second copy of the database on an encrypted USB stick stored separately from the PC. CI only holds the signing subkey.
  - The GPG key is split: the primary key (certify only) exists only in the offline copy; a signing subkey goes into the `release` environment secret `GPG_PRIVATE_KEY`. If the CI secret leaks, the subkey is revoked and replaced, and the published identity stays the same.
  - The KeePass entry holds the ASCII-armored, passphrase-protected primary key, a revocation certificate, the passphrase and the fingerprint. Never the key itself in the repo.
- **Staging data:** not applicable.

## 4. Health

None. A library has no endpoints. `/livez`, `/readyz` and `/health` do not apply, and `health.components` is empty.

The equivalent of a health check for off-core is the CI run on `main` (all checks green on Java 21 and 25) and the Dependabot / vulnerability alerts.

## 5. Observability and watchdog

- **Logs and host metrics:** off (no host)
- **App metrics (`/metrics`):** off (no process)
- **Watchdog:** none (no heartbeat, no backup, no restore test)
- **GitHub Actions probe:** off
- **External HTTP check:** none

Instead:
- **Dependabot alerts and security updates:** vulnerable dependencies appear as alerts and PRs. Switched on by the human (section 11); version update PRs come from `.github/dependabot.yml` (PROJ-2).
- **CI failures on `main`** notify the maintainers through GitHub (CI from PROJ-2).
- **Security reports** come in through GitHub private vulnerability reporting (switched on in section 11). `SECURITY.md`, which points reporters there, does not exist yet: it is an open item in section 11.

## 6. Secrets

No Infisical project: off-core has no runtime and no hosts. The only secrets are for releasing, stored as **GitHub environment secrets** of the environment `release` (required reviewer: the maintainer, tags `v*` only).

| Name | Environment | Purpose |
|---|---|---|
| `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN` | `release` | Central Portal user token for publishing |
| `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE` | `release` | signing the artifacts (Maven Central requires signatures) |

Test keys for ES256 are generated test fixtures, committed in `src/test/resources`, and clearly marked as test-only. They are never secrets.

The GPG primary key is not a CI secret: it exists only in the offline copy (section 3). `GPG_PRIVATE_KEY` holds the signing subkey only.

## 7. Feature flags

- **OpenFeature + flagd:** not applicable. A library has no runtime flags. Unfinished features are kept internal (`.internal` packages, not exported) until they are complete.

## 8. Additional requirements

| Requirement | Decision |
|---|---|
| Maven Central publishing rules (sources, javadoc, signatures, complete POM metadata: license, SCM, developers) | POM metadata (name, description, URL, license, developers, SCM, issue management) is already in the parent POM. Sources and javadoc JARs, signing and publishing through the Central Portal come with the release setup in PROJ-14 |
| Maven Central namespace | `org.open-fitness-framework`, verified by a DNS TXT record on `open-fitness-framework.org` (one-time step, section 11) |
| Release signing | GPG key split into an offline primary key (section 3) and a CI signing subkey (`release` environment, section 6) |
| Reproducible builds | `project.build.outputTimestamp` is set in the parent POM (since `/init`), so that identical sources produce identical JARs. PROJ-2 (AC-7) proves it by building twice and comparing |
| Supply chain | Dependabot for Maven and Actions (PROJ-2); GitHub Actions pinned to commit SHAs (PROJ-2); minimal runtime dependencies (see `docs/stack.md`); all versions as properties in the parent POM; `CODEOWNERS` requires owner review for `.github/`, `.factory/`, `.mvn/` and `pom.xml`. Open gap: the Maven Wrapper downloads Maven without a checksum (`distributionSha256Sum` is missing in `.mvn/wrapper/maven-wrapper.properties`). Not added with PROJ-2: the wrapper (`only-script`) downloads the `.tar.gz` instead of the `.zip` when `unzip` is missing (as in the factory job image), so one checksum cannot match both; it needs `unzip` in `.factory/Dockerfile` first (section 11) |
| No network access | `off-core` contains no network code (briefing 3.3, PRD). HTTP resolvers belong to the components. `json-schema-validator` is used with remote `$ref` loading switched off (`docs/stack.md`); the feature that adds it (PROJ-7) tests that |
| Java versions | Minimum Java 21 (`maven.compiler.release`, enforcer rule), tested on 21 and 25 in CI (PROJ-2) |
| Quality gates | `./mvnw -B verify`: Spotless, Error Prone + NullAway, `-Xlint:all -Werror`, tests, JaCoCo (`off-core` ≥ 90 % line, ≥ 85 % branch), javadoc with doclint. The same checks run in `factory-verify` (`.factory/setup.json`) and in CI (PROJ-2) |
| Vulnerability handling | Dependabot alerts, GitHub private vulnerability reporting and security advisories (sections 5 and 10). `SECURITY.md` still missing (section 11) |
| Data protection | off-core processes no personal data itself and never retrieves referenced evidence (briefing section 5) |
| Availability target, retention, data location | None: no service, no data |
| Conformance | Workflow `.github/workflows/conformance.yml` runs `.github/scripts/run-conformance` on every PR and push to `main`: it builds the runnable adapter JAR, downloads the pinned `off-conformance` release (`OFF_CONFORMANCE_VERSION` in the script, today `0.3.0.dev1`), checks the archive against the release's `SHA256SUMS` and its build provenance attestation (signed by off-conformance's `release.yml` for exactly that tag, on a GitHub-hosted runner) and runs every case. Any failed active case fails the check; disputed cases are reported but never fail it. The report (`summary.json`, `junit.xml`, text reports) is kept as the workflow artifact `conformance-report` for 14 days. Locally: `./mvnw -B package`, then `.github/scripts/run-conformance [--report-dir <dir>]` (needs `gh`, `uv`, `java`; on Windows the temporary directory must be a short path, because suite paths reach 171 characters) |
| Spec tracking | off-core tracks `0.3-draft` (`OffCore.SPEC_VERSION`). Ambiguities go as issues to `open-fitness-framework/off-specification` and are linked in a code comment; a new draft is handled by the runbook in section 10 |

## 9. Deviations from the convention

| What | Instead of the convention | Reason | Date |
|---|---|---|---|
| Deployment | No staging and production, no tier, no hosts | off-core is a library, not a service | 2026-11-28 |
| Pipelines | Project-owned `.github/workflows/ci.yml` (and later `release.yml`) instead of the `factory-pipelines` caller workflow `delivery.yml` | `factory-pipelines` v0.1 always builds a container image and deploys with Compose, which does not fit a library | 2026-11-28 |
| `.factory/delivery.json` | Not created; platform check `delivery-config` removed | No delivery pipeline, so no configuration for it | 2026-11-28 |
| Platform check `workflows` | Added by PROJ-2 together with `ci.yml`, not by `/init` | `actionlint` fails while `.github/workflows/` is empty, and without `delivery.yml` there is no workflow before PROJ-2 | 2026-11-28 |
| Platform specs | Only PROJ-1 (conventions check) and PROJ-2 (CI, adapted to Maven); PROJ-3 to PROJ-7 not generated | No health endpoints, deploys, state or runtime to observe | 2026-11-28 |
| Secrets | GitHub environment secrets (`release`) instead of Infisical | Only release credentials, used by one workflow; no hosts | 2026-11-28 |
| Feature flags | Not applicable | No runtime | 2026-11-28 |

## 10. Runbooks

- **CI red on `main`:** read the failing check in the Actions summary and fix it in a PR. Nothing is deployed, so there is nothing to roll back.
- **Check red with `HTTP Status: 429` from `repo.maven.apache.org`:** Maven Central rate-limited the runner; the code is not at fault. Re-run the failed job ("Re-run failed jobs"). Maven already retries such requests (`.mvn/maven.config`), and CI restores the previous Maven cache when a `pom.xml` changed, so this should be rare; if it becomes frequent, consider a mirror or repository proxy for Maven Central in CI.
- **PR behind `main`, or "This branch cannot be rebased due to conflicts":** the `main` ruleset allows only rebase merges and requires branches to be up to date. Update a PR branch **with rebase**: `gh pr update-branch <n> --rebase`, or in the web UI the arrow next to "Update branch" → "Update with rebase". The plain "Update branch" button adds a merge commit; GitHub then has to replay the original commits onto `main` for the rebase merge, which fails as soon as they conflict, and Dependabot stops maintaining a branch someone else has pushed to.
  - Conflicts are usually neighbouring lines in `features/INDEX.md` (status lines of features built in parallel) or in the parent POM (version properties). Resolve them by rebasing the branch locally, keeping both sides' lines, and pushing with `--force-with-lease`. On a factory branch (`factory/<issue>`) do this only while the factory is not working on it (label `factory:review` or later).
  - Dependabot PRs: comment `@dependabot rebase`, or `@dependabot recreate` if someone else has pushed to the branch.
- **Release (PROJ-14):** one pull request, one tag, one approval. Workflow `.github/workflows/release.yml`, helpers in `scripts/release/`.
  1. **Prepare (pull request).** On a branch: move the entries of "Unreleased" in `CHANGELOG.md` into a new section `## [X.Y.Z]` (keep an empty "Unreleased" above it), then run `scripts/release/prepare X.Y.Z`. It fails if the section is missing; otherwise it adds today's date to the heading, sets `X.Y.Z` in all POMs (from `X.Y.Z-SNAPSHOT`), sets `project.build.outputTimestamp` to the release date and runs `scripts/release/check-version`. Commit (`chore(PROJ-14): release X.Y.Z`), open a PR; its CI and release dry run must be green; merge it.
  2. **Tag on `main`.** `git switch main && git pull && git tag vX.Y.Z && git push origin vX.Y.Z`. Only `v<major>.<minor>.<patch>` on a commit reachable from `main` starts a release; any other tag, or a tag on another branch, fails in the first job before anything is built. Tags cannot be deleted (ruleset "[tf] Prevent tag deletion"): a wrong tag is fixed by the next patch version.
  3. **Checks (automatic, before any upload).** Tag version = version of every POM, no `-SNAPSHOT` anywhere; `CHANGELOG.md` has a section for the version; `./mvnw -B verify` on Java 21 and 25; every JAR has `META-INF/LICENSE` and `Implementation-Version`; the runnable adapter JAR answers `info` with the version (on 21 and 25); the PROJ-2 reproducibility check. A failure names the reason in the job log; nothing is signed or uploaded. Typical case: tag `v0.1.0` while the POMs still say `0.1.0-SNAPSHOT` (step 1 was skipped) → merge the preparation PR and release the next patch version.
  4. **Approve.** The job "Publish to Maven Central" waits in the environment `release`. Approve it in the run (Review deployments → `release` → Approve) after checking that the checks are green and the version is right. Without approval nothing is signed with the release key and nothing is uploaded; if the environment's wait time runs out, the run ends and can be re-run from the Actions page ("Re-run failed jobs").
  5. **Publish (automatic after approval).** The job imports the signing subkey from `GPG_PRIVATE_KEY` (a warning names the fingerprint if the secret contains the primary key: replace it with a subkey-only export, `gpg --armor --export-secret-subkeys <subkey fingerprint>!`), builds and signs all artifacts, assembles one Central Portal bundle (`.asc`, `.md5`, `.sha1` for every file), checks it with `scripts/release/check-bundle` and uploads exactly that bundle with publishing type "automatic". It waits for the portal: if validation fails, the job fails with the portal's messages and nothing is published (fix it, then release the next patch version). Re-running a published version fails the same way ("already exists"), and no second GitHub Release is created.
  6. **GitHub Release (automatic).** Build provenance attestations for every published JAR and the runnable adapter JAR, then a GitHub Release `vX.Y.Z` with the version's `CHANGELOG.md` section as notes, `off-conformance-adapter-X.Y.Z-all.jar` and `SHA256SUMS` (all release JARs).
  7. **Next `-SNAPSHOT` (pull request).** The workflow opens a PR "prepare the next development version X.Y.(Z+1)-SNAPSHOT" that sets all POMs to the next patch `-SNAPSHOT` and adds an empty "Unreleased" section. GitHub does not start CI for PRs opened by a workflow: close and reopen the PR to run the required checks, then merge it. Repository setting needed once: Settings → Actions → General → "Allow GitHub Actions to create and approve pull requests".
  8. **Check.** The artifacts appear on `https://central.sonatype.com/artifact/org.open-fitness-framework/off-core` (search can lag for a few hours; the files are on `repo.maven.apache.org` sooner). Verify one JAR as described in the README ("Verifying a release").
- **Release dry run:** everything of a release except the approval and the upload, with a GPG key generated for the run (never committed, never the release key) and without any secret of the environment `release`.
  - **In CI:** Actions → Release → Run workflow, `dry-run` ticked, optional version (default: the POM version without `-SNAPSHOT`; with an explicit version a missing `CHANGELOG.md` section fails as in a release, without one it is a warning). Pull requests that change `release.yml`, `scripts/release/`, a `pom.xml` or `.mvn/` run it automatically. The checked bundle is kept as the workflow artifact `central-bundle-<version>-dry-run` for 14 days.
  - **Locally:** `scripts/release/dry-run [X.Y.Z]` runs the same steps in a temporary copy of the committed sources (the working tree is not changed) with the local Java, and leaves the bundle in `target/release-dry-run/central-bundle.zip`. Needs `gpg` and `python3`.
  - Until PROJ-13 brings the adapter's `info` command, the dry run only warns that `info` is missing; a real release fails at that check.
- **Signing subkey leaked or expired:** revoke the subkey with the offline primary key (section 3), create a new signing subkey, publish the updated public key to `keys.openpgp.org` and `keyserver.ubuntu.com`, and replace `GPG_PRIVATE_KEY` (subkey-only export) and `GPG_PASSPHRASE` in the environment `release`.
- **Bad release:** Maven Central artifacts cannot be deleted. Publish a fixed patch release and mark the bad version in the release notes and the README.
- **Conformance red:** open the job summary (failed cases with their `FAIL` lines) or the artifact `conformance-report` (`cases/<id>/` holds the adapter's stdout, stderr and result for each failure). Reproduce locally with `.github/scripts/run-conformance`, fix off-core in a PR. If the case itself looks wrong, open an issue in `open-fitness-framework/off-conformance`; if the specification is ambiguous, in `open-fitness-framework/off-specification`.
- **New off-conformance release:** in a PR, set `OFF_CONFORMANCE_VERSION` in `.github/scripts/run-conformance` to the new version (as on the [releases page](https://github.com/open-fitness-framework/off-conformance/releases)) and read its release notes (cases added, withdrawn or changed in status). The Conformance check of that PR shows whether off-core passes; fix any failure in the same or an earlier PR. Versions follow the specification: `0.3.0.devN` while it is `0.3-draft`, then `0.3.0` and `0.3.0.postN`.
- **Vulnerability in a dependency:** merge the Dependabot PR (or upgrade by hand), then make a patch release.
- **Vulnerability in off-core:** handle it through a GitHub security advisory (private fork), make a patch release, publish the advisory.
- **Spec change (new draft):** open a tracking issue, write specs for the changes, update the `specVersion` constant and `info` output.

## 11. One-time steps (human)

- [x] GitHub Actions allowed in the repo (Settings → Actions → General)
- [ ] Dependabot alerts and security updates on; private vulnerability reporting on. State 2026-11-29: alerts on; **security updates and private vulnerability reporting still off**
- [x] Branch protection on `main`: PR required, CI checks required (organisation rulesets "[tf] Protect default branch" and "[tf] Require PR and status checks", with `Checks (Java 21)` and `Checks (Java 25)` required)
- [x] Before PROJ-14: Central Portal account, namespace `org.open-fitness-framework` verified with a DNS TXT record on `open-fitness-framework.org`
- [x] Before PROJ-14: GPG release key created, public key on a keyserver, offline copy at the location named in section 3
- [x] Before PROJ-14: GitHub environment `release` (required reviewer: you, tags `v*` only) with the secrets from section 6 (`GPG_PRIVATE_KEY` holds the signing subkey only)
  - Administrators may still bypass the environment's protection rules (GitHub setting "Allow administrators to bypass configured protection rules" is on). Decision 2026-11-29: keep it until the project approaches 1.0, then switch it off so that every release needs the approval.
- [ ] Add `SECURITY.md` (supported versions, report through GitHub private vulnerability reporting). Section 5 relies on it; not created by PROJ-1, which may only change docs
- [ ] Add `distributionSha256Sum` for the Maven distribution to `.mvn/wrapper/maven-wrapper.properties`, so the wrapper verifies what it downloads. Prerequisite: `unzip` in `.factory/Dockerfile`, otherwise the wrapper falls back to the `.tar.gz`, whose checksum differs (found in PROJ-2)

## 12. Check by the factory

- **Date:** 2026-11-28 (PROJ-1, issue #4)
- **Basis:** this document (sections 1–11 and the deviations in section 9), `docs/briefing.md`, `docs/PRD.md`, `docs/stack.md`, `.factory/setup.json` and the skeleton. The factory guide `conventions/README.md` was not available in the job, so the check used the convention as summarised in this document and the acceptance criteria of PROJ-1.
- **Code state:** skeleton only (`OffCore`, the adapter's `Main`, one test each). There was no library code yet, so the code checks only cover the skeleton.
- **Result:** no contradiction to "not deployed as a service", no network code, no committed secrets. Gaps closed in this document: GPG offline location (section 3), additional requirements (section 8). Two open items for the human (section 11): `SECURITY.md` missing, Maven Wrapper without checksum. No question for the issue was needed: the only decision reserved for the human (GPG offline location) was already answered in issue #4.

| Checked item | Result |
|---|---|
| State | None. The resolvers only read, the adapter writes to stdout only, no caches or global state (section 3) |
| External dependencies | None at runtime. No network or clock calls (`java.net`, HTTP clients, `Instant.now()`) in the skeleton; `java-json-canonicalization`, `json-schema-validator`, Jackson and JSpecify are local libraries, only in `dependencyManagement` so far. Remote `$ref` loading of `json-schema-validator` must stay off (section 8). Build-time downloads (Maven Central, Maven Wrapper) are not runtime dependencies |
| Operational requirements | Maven Central rules, namespace, signing, reproducible builds, supply chain, no network, Java versions, quality gates, vulnerability handling, data protection, spec tracking: each mapped in section 8 |
| Deviations | All seven in section 9 are consistent with the briefing, PRD and stack. No requirement contradicts them. The missing `workflows` check in `.factory/setup.json` is the documented deviation, not a gap |
| Stack vs. `.factory/setup.json` | Consistent: `format` = Spotless, `lint` = compile with Error Prone + NullAway and `-Werror`, `test` = tests, `build` = `verify` with JaCoCo and javadoc. No change needed |
| Secrets | No secret values in the repo (searched for private keys, PGP blocks, tokens). Only secret names in section 6. The GPG key itself never appears; only its offline location (section 3) |
| Placeholders | None left in this document |
