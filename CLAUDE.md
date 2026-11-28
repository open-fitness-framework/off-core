# Project Map

This project runs through the **Software Factory**. off-core is a Java library (no UI, no service).

## Workflow
1. `/init`: once at the start (done). Briefing → vision (`docs/PRD.md`), stack (`docs/stack.md`), API guide (`docs/design-system.md`), operations (`docs/operations.md`), feature map (`features/INDEX.md`), skeleton.
2. `/write-spec PROJ-X`: write the spec for a feature in an interview → `features/PROJ-X-name/spec.md`. The spec is the contract.
3. `/to-factory PROJ-X`: hand over to the factory. The factory builds, tests and opens a pull request.
4. Review and merge the pull request.

## Where things are
- `docs/briefing.md`: starting point and scope
- `docs/PRD.md`: vision and goals
- `docs/stack.md`: technical decisions and conventions (binding for the factory)
- `docs/design-system.md`: API and output guide (records, `Validation<T>`, naming, CLI output)
- `docs/operations.md`: not deployed as a service; CI, release, deviations
- `features/`: feature map and per feature `spec.md` (you), `design.md` + `qa-report.md` (factory)
- `.factory/setup.json`: how to install and check; `.factory/Dockerfile`: adds the JDK to the factory job image
- Specification: https://github.com/open-fitness-framework/off-specification (tracks `0.3-draft`)

## Rules
- Spec first, then implementation. No feature without `spec.md`.
- `./mvnw -B verify` must be green (format, Error Prone + NullAway, tests, coverage, javadoc).
- No network, no clock, no global state in `off-core`. Spec ambiguities become issues on the specification repo.
- Commits: `type(PROJ-X): description`, in English.
