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

- **Source of truth:** the GitHub repository. Released artifacts are immutable on Maven Central.
- **Offline copy of the release signing key (GPG):** _open — location to be named before PROJ-14 (e.g. "password manager of the maintainer, entry off-core release GPG"), never the key itself_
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
- **Dependabot alerts and security updates** are on. Vulnerable dependencies appear as alerts and PRs.
- **CI failures on `main`** notify the maintainers through GitHub.
- **Security reports** come in through GitHub private vulnerability reporting (`SECURITY.md`).

## 6. Secrets

No Infisical project: off-core has no runtime and no hosts. The only secrets are for releasing, stored as **GitHub environment secrets** of the environment `release` (required reviewer: the maintainer, tags `v*` only).

| Name | Environment | Purpose |
|---|---|---|
| `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_TOKEN` | `release` | Central Portal user token for publishing |
| `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE` | `release` | signing the artifacts (Maven Central requires signatures) |

Test keys for ES256 are generated test fixtures, committed in `src/test/resources`, and clearly marked as test-only. They are never secrets.

## 7. Feature flags

- **OpenFeature + flagd:** not applicable. A library has no runtime flags. Unfinished features are kept internal (`.internal` packages, not exported) until they are complete.

## 8. Additional requirements

| Requirement | Decision |
|---|---|
| Maven Central publishing rules (sources, javadoc, signatures, complete POM metadata: license, SCM, developers) | Met by the release setup in PROJ-14 |
| Reproducible builds | `project.build.outputTimestamp` set in the parent POM, so that identical sources produce identical JARs (PROJ-2) |
| Supply chain | Dependabot for Maven and Actions; GitHub Actions pinned to commit SHAs; minimal runtime dependencies (see `docs/stack.md`) |
| Availability target, retention, data location | None: no service, no data |
| Spec tracking | Ambiguities go as issues to `open-fitness-framework/off-specification` |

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
- **Release (after PROJ-14):** set the version in the POMs, tag `vX.Y.Z` on `main`, approve the `release` environment, check the artifacts on Maven Central, bump to the next `-SNAPSHOT`.
- **Bad release:** Maven Central artifacts cannot be deleted. Publish a fixed patch release and mark the bad version in the release notes and the README.
- **Vulnerability in a dependency:** merge the Dependabot PR (or upgrade by hand), then make a patch release.
- **Vulnerability in off-core:** handle it through a GitHub security advisory (private fork), make a patch release, publish the advisory.
- **Spec change (new draft):** open a tracking issue, write specs for the changes, update the `specVersion` constant and `info` output.

## 11. One-time steps (human)

- [ ] GitHub Actions allowed in the repo (Settings → Actions → General)
- [ ] Dependabot alerts and security updates on; private vulnerability reporting on
- [ ] Branch protection on `main`: PR required, CI checks required
- [ ] Before PROJ-14: Central Portal account, namespace `org.open-fitness-framework` verified with a DNS TXT record on `open-fitness-framework.org`
- [ ] Before PROJ-14: GPG release key created, public key on a keyserver, offline copy at the location named in section 3
- [ ] Before PROJ-14: GitHub environment `release` (required reviewer: you, tags `v*` only) with the secrets from section 6
