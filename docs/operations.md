# Operations: off-core

> Created by `/init` on 2026-11-28. Basis: the Software Factory operations conventions (`conventions/README.md` in the factory repo).
> **off-core is a Java library and is not deployed as a service.** It reaches its users as Maven artifacts on Maven Central. The service parts of the convention (environments, tiers, state, backup, health, observability, watchdog, flags) do not apply. Every deviation is listed under "Deviations" below with a reason.
> **Never put secret values here**, only their names.

## 1. Environments and placement

| Environment | Where | Trigger | Data |
|---|---|---|---|
| test | GitHub runner (CI only), Java 21 and 25 | every PR, push to `main` | test fixtures in `src/test/resources` (spec examples, guides, generated test keys) |
| staging | – (none) | – | – |
| production | – (none). Releases go to **Maven Central** | release tag `v*` with approval on the GitHub environment `release` (PROJ-14) | – |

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
- **PR behind `main`, or "This branch cannot be rebased due to conflicts":** the `main` ruleset allows only rebase merges and requires branches to be up to date. Update a PR branch **with rebase**: `gh pr update-branch <n> --rebase`, or in the web UI the arrow next to "Update branch" → "Update with rebase". The plain "Update branch" button adds a merge commit; GitHub then has to replay the original commits onto `main` for the rebase merge, which fails as soon as they conflict, and Dependabot stops maintaining a branch someone else has pushed to.
  - Conflicts are usually neighbouring lines in `features/INDEX.md` (status lines of features built in parallel) or in the parent POM (version properties). Resolve them by rebasing the branch locally, keeping both sides' lines, and pushing with `--force-with-lease`. On a factory branch (`factory/<issue>`) do this only while the factory is not working on it (label `factory:review` or later).
  - Dependabot PRs: comment `@dependabot rebase`, or `@dependabot recreate` if someone else has pushed to the branch.
- **Release (after PROJ-14):** set the version in the POMs, tag `vX.Y.Z` on `main`, approve the `release` environment, check the artifacts on Maven Central, bump to the next `-SNAPSHOT`.
- **Bad release:** Maven Central artifacts cannot be deleted. Publish a fixed patch release and mark the bad version in the release notes and the README.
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
