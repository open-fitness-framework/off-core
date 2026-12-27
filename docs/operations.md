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
| production | – (none). Releases go to **Maven Central** | release tag `vX.Y.Z` (or a rehearsal `vX.Y.Z-rc.N`) with approval on the GitHub environment `release` (PROJ-14, PROJ-17) | – |

**Documentation-only changes** (every changed file is in `docs/**`, `features/**` or a `*.md` file in the repository root) skip the expensive work, decided 2026-12-05:
- `ci.yml` still starts both `Checks (Java …)` jobs, because they are required status checks; a workflow-level path filter would leave them pending and block the merge. Their first step (`.github/scripts/docs-only`) compares the change with the PR's base or the previous commit on `main`; for a documentation-only change, Java setup, cache, all checks and the JaCoCo upload are skipped and the jobs report success after a few seconds. Anything else in the diff, or a case the script cannot decide (new branch, missing base), runs everything.
- `conformance.yml` is not a required check and is skipped with a workflow-level `paths-ignore` for the same patterns.
- Safe because no build step or test reads these files: the `README.md` a test reads lies in `src/test/resources/keys/`, and the test of `scripts/release/check-adapter-info` reads no documentation. `release.yml` (tags) is not filtered.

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
| `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN` | `release` | Central Portal user token for publishing: name and password of the token as **two** secrets, never `name:password` in one |
| `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE` | `release` | signing the artifacts (Maven Central requires signatures) |
| `RELEASE_APP_CLIENT_ID`, `RELEASE_APP_PRIVATE_KEY` | – (organisation or repository secrets, **not** in `release`) | optional: GitHub App that opens the next-snapshot pull request so that its checks start (section 11) |

`release.yml` passes these six secrets **by name** to the publish stage of the release component of factory-pipelines (PROJ-17). Only its publish job, bound to the environment `release`, receives the environment secrets, after the approval; its preflight checks them before anything is uploaded. Never `secrets: inherit`: it passes nothing to a reusable workflow of another owner (factory-pipelines is not in this organization), so the secrets arrive empty (rehearsal `v0.2.0-rc.2`, 2026-12-08). A new secret the component needs must be added by name to the `secrets:` of the `publish` job in `release.yml`.

Test keys for ES256 are generated test fixtures, committed in `src/test/resources`, and clearly marked as test-only. They are never secrets.

The GPG primary key is not a CI secret: it exists only in the offline copy (section 3). `GPG_PRIVATE_KEY` holds the signing subkey only.

## 7. Feature flags

- **OpenFeature + flagd:** not applicable. A library has no runtime flags. Unfinished features are kept internal (`.internal` packages, not exported) until they are complete.

## 8. Additional requirements

| Requirement | Decision |
|---|---|
| Maven Central publishing rules (sources, javadoc, signatures, complete POM metadata: license, SCM, developers) | POM metadata (name, description, URL, license, developers, SCM, issue management) is already in the parent POM. Sources and javadoc JARs and CycloneDX SBOMs come from the POM profile `release` (PROJ-14); since PROJ-17 the release component of factory-pipelines checks the deposited artifacts against the Central rules, signs them after the approval and publishes them through the Central Portal |
| Maven Central namespace | `org.open-fitness-framework`, verified by a DNS TXT record on `open-fitness-framework.org` (one-time step, section 11) |
| Release signing | GPG key split into an offline primary key (section 3) and a CI signing subkey (`release` environment, section 6) |
| Reproducible builds | `project.build.outputTimestamp` is set in the parent POM (since `/init`), so that identical sources produce identical JARs. PROJ-2 (AC-7) proves it on every pull request by building `off-core` twice and comparing (`.github/scripts/check-reproducible`); every release, rehearsal and release dry run also compares all JARs of a second build (release component, PROJ-17) |
| Supply chain | Dependabot for Maven and Actions (PROJ-2); GitHub Actions pinned to commit SHAs (PROJ-2); minimal runtime dependencies (see `docs/stack.md`); all versions as properties in the parent POM; `CODEOWNERS` requires owner review for `.github/`, `.factory/`, `.mvn/` and `pom.xml`. the Maven Wrapper verifies the Maven distribution against `distributionSha256Sum` in `.mvn/wrapper/maven-wrapper.properties` when it installs Maven, not on later runs. Since Wrapper 3.4.0 it always downloads the `.zip` and needs no `unzip`, so one checksum fits every environment. Dependabot recalculates the SHA-256 when it updates Maven (it does not maintain `distributionSha512Sum`); a manual change of `distributionUrl` must change the checksum too. Apache publishes only a SHA-512, so check the downloaded `.zip` against that before calculating the SHA-256 |
| No network access | `off-core` contains no network code (briefing 3.3, PRD). HTTP resolvers belong to the components. `json-schema-validator` is used with remote `$ref` loading switched off (`docs/stack.md`); the feature that adds it (PROJ-7) tests that |
| Java versions | Minimum Java 21 (`maven.compiler.release`, enforcer rule), tested on 21 and 25 in CI (PROJ-2) |
| Quality gates | `./mvnw -B verify`: Spotless, Error Prone + NullAway, `-Xlint:all -Werror`, tests, JaCoCo (`off-core` ≥ 90 % line, ≥ 85 % branch), javadoc with doclint. The same checks run in `factory-verify` (`.factory/setup.json`) and in CI (PROJ-2). Since PROJ-18 also the **memory gate** (see below) |
| Memory gate (PROJ-18) | `off-core/src/test/java/.../memory/MemoryGateIT` runs as an integration test (Maven Failsafe, phase `integration-test`): once per `./mvnw -B verify`, not in `./mvnw -B test` and not with `-DskipITs`. Each of its two tests generates a set at test time (fresh P-256 key, 16 report JWS, 250 to 256 MiB of resolved bytes; L100: large `details`, every record used; M10: many small records, every tenth used) into a temporary folder and starts a fresh JVM with `-Xmx600m` (the JDK's default garbage collector, no other memory option) that loads the folder into an `InMemoryResolver` and makes one combined call (`Evaluator.evaluateWithInventory`). The test fails if the child does not return `completed` / `FIT`, runs out of memory, or does not return within 10 minutes ("did not complete", naming the set and the limit). **`verify` therefore needs about 1 GB of free memory** for the forked JVM, plus about 270 MiB of temporary disk space per set while it runs. It runs on Java 21 and 25 in CI. The time it adds to `verify` is stated in `features/PROJ-18-evaluation-memory/qa-report.md`. The on-demand measurement of the smallest heap per set is PROJ-20 (next row) |
| Memory measurement (PROJ-20) | On demand only, **not** part of `./mvnw -B verify` or CI. It measures, per set, the **smallest heap** at which one evaluation of 250 to 256 MiB of resolved bytes completes in a fresh JVM: the heap ladder 288, 320, … MiB in steps of 32 MiB up to the highest heap, plus 600 MiB (the gate's `-Xmx600m`); 600 MiB is tried first, the rest is a bisection. Seven sets, all generated at test time by the current checkout (fresh key, 16 report JWS): L100, L10 (large `details`, every / every tenth record used), M100, M10 (many small records, every / every tenth used), EXCLUDED (other `snapshotId`), QUARANTINED (one report `id`, 16 payloads), DUPLICATES (one payload signed 16 times). **Command:** `.github/scripts/measure-memory [--target current\|<tag>] [--sets L100,M10,…] [--max-heap <MiB>] [--runs <n>] [--out <file>]`. Inputs: the **target version** (`current`, the default, is the checked-out sources; a git tag such as `v0.2.0` is built in a temporary worktree, and a version without the combined call is measured through `Evaluator.evaluate`), the **sets** (default all seven), the **highest heap** (a multiple of 32 from 608 to 4,096 MiB, default 4,096) and the number of **timed runs** (default 3). It prints one Markdown table naming the target version, the call, the highest heap and the timed runs, with one row per set: resolved bytes, smallest heap (or `> <highest heap>`, or `time limit at <heap>`), ratio ((smallest heap − resolved bytes) / resolved bytes) and wall time (median of the timed runs at the highest heap, from the call to its return). An evaluation that does not return within 10 minutes ends the search for its set (`time limit at <heap>`). **The run fails** (exit code 1) if, on a version with the combined call, L100, M10, EXCLUDED, QUARANTINED or DUPLICATES does not complete at 600 MiB or hits the time limit (M100 and L10 never fail it), or if an evaluation ends for another reason than `OutOfMemoryError` or the time limit (another decision, an exception, a JVM killed by a memory limit), naming the set and the reason; wrong inputs or a target that cannot be built fail before any evaluation (exit code 2). A machine needs free memory for the highest heap plus about 1 GB, and about 300 MiB of temporary disk space per set. **Workflow:** `.github/workflows/memory-measurement.yml`, started by hand (Actions → Memory measurement → Run workflow; inputs: target version, sets). It runs on Java 21 with a highest heap of 4,096 MiB and 3 timed runs, one job per set in parallel, and writes one combined table to the job summary (the rows are also kept as artifacts `memory-row-<set>` for 30 days). **The full before-and-after tables for all seven sets come from two runs of the workflow:** one with target `v0.2.0` and one with target `current` started on `main`. The factory proves the run on three rows only (`features/PROJ-20-memory-measurement-run/qa-report.md`); the measured ratios of L100 and M10 are in the Javadoc of `EvaluationLimits` |
| Vulnerability handling | Dependabot alerts, GitHub private vulnerability reporting and security advisories (sections 5 and 10). `SECURITY.md` still missing (section 11) |
| Data protection | off-core processes no personal data itself and never retrieves referenced evidence (briefing section 5) |
| Availability target, retention, data location | None: no service, no data |
| Conformance | Workflow `.github/workflows/conformance.yml` runs `.github/scripts/run-conformance` on every PR and push to `main`: it builds the runnable adapter JAR, downloads the pinned `off-conformance` release (`OFF_CONFORMANCE_VERSION` in the script, today `0.3.0.dev1`), checks the archive against the release's `SHA256SUMS` and its build provenance attestation (signed by off-conformance's `release.yml` for exactly that tag, on a GitHub-hosted runner) and runs every case. Any failed active case fails the check; disputed cases are reported but never fail it. The report (`summary.json`, `junit.xml`, text reports) is kept as the workflow artifact `conformance-report` for 14 days. Locally: `./mvnw -B package`, then `.github/scripts/run-conformance [--report-dir <dir>]` (needs `gh`, `uv`, `java`; on Windows the temporary directory must be a short path, because suite paths reach 171 characters) |
| Spec tracking | off-core tracks `0.3-draft` (`OffCore.SPEC_VERSION`). Ambiguities go as issues to `open-fitness-framework/off-specification` and are linked in a code comment; a new draft is handled by the runbook in section 10 |

## 9. Deviations from the convention

| What | Instead of the convention | Reason | Date |
|---|---|---|---|
| Deployment | No staging and production, no tier, no hosts | off-core is a library, not a service | 2026-11-28 |
| Pipelines | Project-owned `.github/workflows/ci.yml` instead of the `factory-pipelines` caller workflow `delivery.yml`. The release is not project-owned any more: `release.yml` calls the two stages of the release component of factory-pipelines **v0.4.2**, `java-release-build.yml` and `java-release-publish.yml`, with the secrets passed by name (PROJ-17, 2026-12-08) | `factory-pipelines` v0.1 always builds a container image and deploys with Compose, which does not fit a library | 2026-11-28 |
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
- **Release (PROJ-14, PROJ-17):** one pull request, one tag, one approval. `.github/workflows/release.yml` calls the two stages of the shared release component of factory-pipelines (`java-release-build.yml` and `java-release-publish.yml`, both `@v0.4.2`, the secrets passed by name: section 6), configured in `.factory/release.json`. To move to a newer factory-pipelines version, change both references together. The general flow, the modes, what each stage checks and the recovery rules are in the component's [`java-release/README.md`](https://github.com/thorsten-reitz/factory-pipelines/blob/v0.4.2/java-release/README.md); this section lists only what is specific to off-core.
  - **What a release publishes:** on Maven Central `org.open-fitness-framework:off-parent` (POM), `off-core` and `off-conformance-adapter` (JAR, sources, javadoc; the adapter also as runnable JAR with classifier `all`), each module with CycloneDX SBOMs (JSON and XML), every file signed with the CI signing subkey; build provenance attestations for every JAR on Central and the runnable JAR; the GitHub Release `vX.Y.Z` ("off-core X.Y.Z") with the version's `CHANGELOG.md` section, the Central coordinates and verification commands as notes, `off-conformance-adapter-X.Y.Z-all.jar` and `SHA256SUMS` over that file.
  - **off-core's own check:** `scripts/release/check-adapter-info "$VERSION"` runs `java -jar off-conformance-adapter-X.Y.Z-all.jar info --out <file>` on Java 21 and 25 and requires exit 0, an empty stdout and the release version in the result (PROJ-14 AC-4). The component's generic probe cannot do this: it reads stdout, and the adapter writes only to `--out`.
  1. **Prepare (pull request).** List the changes under `## [Unreleased]` in `CHANGELOG.md` as usual. On a branch run `scripts/release/prepare X.Y.Z` (needs `curl`, `tar`, `python3`; it runs the component's preparation in exactly the version `release.yml` calls): `## [Unreleased]` becomes `## [X.Y.Z] - <today>` (or an existing `## [X.Y.Z]` gets the date), every POM gets `X.Y.Z` and `project.build.outputTimestamp` the date. It changes nothing if there is nothing to release. Commit (`chore(PROJ-14): release X.Y.Z`), open a PR; its CI and release dry run must be green; merge it.
  2. **Rehearsal before the next real release** (and after larger changes to the release setup): `git tag vX.Y.Z-rc.1 <commit on main> && git push origin vX.Y.Z-rc.1`, then approve. It runs the whole path with version `X.Y.Z-rc.1`: the preflight checks the secrets, key and passphrase and the Central login; Central validates the signed bundle and the component drops the deployment, so nothing is published on Central; the GitHub Release `vX.Y.Z-rc.1` is a pre-release marked as a rehearsal and may stay; the snapshot change is only shown. A failure here costs nothing: fix it and tag `-rc.2`.
  3. **Tag on `main`.** `git switch main && git pull && git tag vX.Y.Z && git push origin vX.Y.Z`. Any other tag form, a tag on a commit not on `main`, or a version already on Central or with a GitHub Release fails in the first job before anything is built.
  4. **Approve.** After the checks the publish stage waits in the environment `release`: Actions → the run → Review deployments → `release` → Approve. Without approval nothing is signed with the release key and nothing is uploaded.
  5. **Publish (automatic).** The preflight first (all problems at once; e.g. `MAVEN_CENTRAL_TOKEN` in the form `name:password`, or a passphrase that does not fit the key; a warning names the fingerprint if `GPG_PRIVATE_KEY` holds the primary key). Then the component signs exactly the files the build stage built and checked (nothing is rebuilt), uploads the bundle with automatic publishing and waits until Central reports it published; then attestations, the GitHub Release and the snapshot PR.
  6. **Next `-SNAPSHOT` (pull request).** The PR from `release/next-snapshot-X.Y.Z` sets all POMs to `X.Y.(Z+1)-SNAPSHOT` and adds an empty "Unreleased" section. Once the GitHub App secrets exist (section 11), its checks start on their own; until then it is opened with the workflow token and its checks start only after closing and reopening it. Merge it when green.
  7. **Check.** The artifacts appear on `https://central.sonatype.com/artifact/org.open-fitness-framework/off-core` (search can lag for a few hours; the files are on `repo.maven.apache.org` sooner). Verify one JAR as described in the README ("Verifying a release").
  - **Failure before the approval** (checks, adapter `info`, reproducibility, Central rules): nothing is published. Fix it on `main`, prepare and tag the next patch version.
  - **Failure after the approval** (preflight, upload, GitHub Release, snapshot PR): **"Re-run failed jobs"** in the same run (the build stage's artifacts live 7 days) and approve again. What is already published is recognised and skipped (Central, an existing GitHub Release; a draft of the failed attempt is replaced). Never "Re-run all jobs" and never a new tag for the same version: the first job stops because the version is already (partly) published.
  - **Tags are never moved or deleted** (fix forward with the next patch version). The first job warns if no tag ruleset protects `v*` against updates and deletion without bypass (section 11).
- **Release dry run:** the build stage of a release without the approval and without any secret: all checks on Java 21 and 25, the reproducible second build, the Central artifacts deposited and checked, the bundle signed with a GPG key generated for the run (never the release key); nothing is uploaded.
  - **In CI:** Actions → Release → Run workflow, `dry-run` ticked, optional version (default: the POM version without `-SNAPSHOT`; with an explicit version a missing `CHANGELOG.md` section fails as in a release, without one it is a warning). Pull requests that change `release.yml`, `.factory/release.json`, `scripts/release/`, a `pom.xml` or `.mvn/` run it automatically. The deposited artifacts, the release files and the dry-run bundle are kept as workflow artifacts for 14 days; the run summary previews the release notes.
  - **Locally,** in a throwaway copy of the repository (the commands change the POMs): get the component (`curl -fsSL https://github.com/thorsten-reitz/factory-pipelines/archive/v0.4.2.tar.gz | tar -xz`), then with `r="python3 factory-pipelines-0.4.2/java-release/release.py --project <copy>"`: `$r set-version X.Y.Z`, `$r run verify X.Y.Z`, `$r check-jars X.Y.Z`, `$r run checks X.Y.Z`, `$r reproducible X.Y.Z`, `$r stage X.Y.Z --out <dir>/staging`, `$r bundle X.Y.Z --staging <dir>/staging --out <dir>/central-bundle.zip --throwaway`. Needs `python3` (≥ 3.10), `gpg` and a JDK; `$r --help` lists every command.
- **Signing subkey leaked or expired:** revoke the subkey with the offline primary key (section 3), create a new signing subkey, publish the updated public key to `keys.openpgp.org` and `keyserver.ubuntu.com`, and replace `GPG_PRIVATE_KEY` (subkey-only export) and `GPG_PASSPHRASE` in the environment `release`.
- **Bad release:** Maven Central artifacts cannot be deleted. Publish a fixed patch release and mark the bad version in the release notes and the README.
- **Conformance red:** open the job summary (failed cases with their `FAIL` lines) or the artifact `conformance-report` (`cases/<id>/` holds the adapter's stdout, stderr and result for each failure). Reproduce locally with `.github/scripts/run-conformance`, fix off-core in a PR. If the case itself looks wrong, open an issue in `open-fitness-framework/off-conformance`; if the specification is ambiguous, in `open-fitness-framework/off-specification`.
- **New off-conformance release:** in a PR, set `OFF_CONFORMANCE_VERSION` in `.github/scripts/run-conformance` to the new version (as on the [releases page](https://github.com/open-fitness-framework/off-conformance/releases)) and read its release notes (cases added, withdrawn or changed in status). The Conformance check of that PR shows whether off-core passes; fix any failure in the same or an earlier PR. Versions follow the specification: `0.3.0.devN` while it is `0.3-draft`, then `0.3.0` and `0.3.0.postN`.
- **Memory measurement failed (PROJ-20):** open the job of the failing set; the notes under its table name the set and the reason. "smallest heap … is above 600 MiB" or "time limit at …" for L100, M10, EXCLUDED, QUARANTINED or DUPLICATES is a memory regression: reproduce locally with `.github/scripts/measure-memory --sets <set>` and fix it in a PR (the gate in `verify` covers only L100 and M10). "unexpected decision" or "exception" is a bug in the generator or in off-core, not a memory result. "killed from outside" means the runner had too little memory for the heap tried: re-run the job.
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
- [ ] Before the first rehearsal (PROJ-17): tag ruleset for this repository, target tags `refs/tags/v*`, "Restrict updates" and "Restrict deletions", **no bypass** (Settings → Rules → Rulesets). The organisation ruleset "[tf] Prevent tag deletion" may not restrict updates; without a complete ruleset the release's first job warns
- [ ] Optional (PROJ-17): GitHub App of the organisation with `contents: write` and `pull-requests: write`, installed for this repository, and the secrets `RELEASE_APP_CLIENT_ID`, `RELEASE_APP_PRIVATE_KEY` as organisation or repository secrets (section 6). Then the next-snapshot pull request runs its checks on its own
- [x] Settings → Actions → General → "Allow GitHub Actions to create and approve pull requests" (needed while the next-snapshot pull request is opened with the workflow token)
- [ ] Add `SECURITY.md` (supported versions, report through GitHub private vulnerability reporting). Section 5 relies on it; not created by PROJ-1, which may only change docs
- [x] Add `distributionSha256Sum` for the Maven distribution to `.mvn/wrapper/maven-wrapper.properties`, so the wrapper verifies what it downloads (found in PROJ-2; `unzip` in `.factory/Dockerfile` is not needed since Wrapper 3.4.0)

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
