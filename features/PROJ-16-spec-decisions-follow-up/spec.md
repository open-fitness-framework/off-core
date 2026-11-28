# PROJ-16: Follow-up to the Specification Decisions (off-specification#7–#11)

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3, PROJ-4 (merged) and PROJ-15: this feature changes their code; it must not be built before PROJ-15 is merged.
- Specification changes, all merged into `off-specification` `main`:
  - [#12](https://github.com/open-fitness-framework/off-specification/pull/12) (closes #7: absolute URI with fragment)
  - [#13](https://github.com/open-fitness-framework/off-specification/pull/13) (closes #8: `iri` values are ASCII URIs)
  - [#14](https://github.com/open-fitness-framework/off-specification/pull/14) (closes #9: integer notation)
  - [#15](https://github.com/open-fitness-framework/off-specification/pull/15) (closes #10: no undefined members)
  - [#16](https://github.com/open-fitness-framework/off-specification/pull/16) (closes #11: field formats, `result.reason`, `mediaType`, reason code for invalid reports, `classification`, extensions in decisions, `requiredExtensions`)

## User Stories
- As a developer of the OFE, OVA or OFC I want off-core to follow the decided specification text exactly, so that objects it accepts are valid under the current `0.3-draft`.
- As a reader of off-core's Javadoc I want each rule to point to the decided specification section, not to an "interim" behaviour, so that I know which rules are settled.

## Out of Scope
- Any other behaviour change: the decisions of #7–#10 and points 1–6 of #11 already match off-core's behaviour.
- Rewriting the acceptance criteria, `design.md` or `qa-report.md` of PROJ-3, PROJ-4 and PROJ-15 (historical records of what was built).
- The example keys of Appendix A and the guides ([off-specification#17](https://github.com/open-fitness-framework/off-specification/issues/17)).
- The word "provisional" for the extension identifiers E1–E5 (`Extensions`): that is the specification's own wording in §2.2 and stays.

## Acceptance Criteria

### Behaviour (§4.1 as changed by off-specification#16, point 7)
- [ ] AC-1: Given a report body with `"requiredExtensions": []`, when it is read or built, then `EMPTY_ARRAY` is reported at `/…/requiredExtensions` (previously accepted, PROJ-4 AC-34).
- [ ] AC-2: Given a trust policy or an evaluation request with `"requiredExtensions": []`, when it is read or built, then `EMPTY_ARRAY` is reported at `/requiredExtensions`.
- [ ] AC-3: Given a profile with `"requiredExtensions": []`, then `EMPTY_ARRAY` is reported as before (PROJ-15 AC-14), with the same code and pointer as AC-1 and AC-2.
- [ ] AC-4: Given any of these objects without `requiredExtensions`, then it is valid as before; a non-empty `requiredExtensions` behaves as before (`UNSUPPORTED_EXTENSION`, `DUPLICATE_EXTENSION` / `DUPLICATE_ENTRY`, `INVALID_URI`).
- [ ] AC-5: Given the round trip of PROJ-4/PROJ-15, then a model never produces `"requiredExtensions": []` when converted back to JSON.

### Code documentation
- [ ] AC-6: Given the Javadoc and code comments of `off-core`, then no rule decided by off-specification#7–#11 is described as "interim" or "provisional"; each references the decided section of OFF 0.3 and the issue as "decided in off-specification#N".
- [ ] AC-7: Given the `ViolationCode` mapping, then structural codes are documented as mapping to `INVALID_VALUE` and `VALIDITY_ORDER` to `INVALID_TIME` per §6.3 (off-specification#16), without "provisional"; the mapping itself is unchanged.
- [ ] AC-8: Given the tests, then no display name says "provisional" for these rules, and the test for AC-1–AC-3 names §4.1 in its display name.
- [ ] AC-9: Given the decision reader (PROJ-15 AC-39), then its documentation states that `advisory` and `statusChecks` are extension members a decision may carry only when its request declares the extension (§11, off-specification#16), and that off-core rejects them with `UNSUPPORTED_EXTENSION` because it supports no extension; behaviour unchanged.

### Feature documents
- [ ] AC-10: Given the specs of PROJ-3, PROJ-4 and PROJ-15, then they already carry the superseding lines (added by the human, revision 2026-11-28); the factory does not change any `spec.md`.
- [ ] AC-11: Given `./mvnw -B verify`, then all gates pass (format, Error Prone/NullAway, tests, coverage ≥ 90 % lines / ≥ 85 % branches, javadoc).

## Edge Cases
- EC-1: Report body with `"requiredExtensions": ["https://www.open-fitness-framework.org/spec/0.3/extensions/E4"]` → `UNSUPPORTED_EXTENSION` as before.
- EC-2: Request with `"requiredExtensions": []` and `"scope": {"kind": "selection", …}` → `EMPTY_ARRAY` and `UNDECLARED_EXTENSION` (both reported).
- EC-3: Builder with an explicitly empty list of extensions → `EMPTY_ARRAY`, same pointer as reading.

## Technical Requirements (optional)
- No new public API; no change to codes or their mapping.
- Follows `docs/stack.md` and `docs/design-system.md`.

## Open Questions
- [ ] _none_

## Product Decisions
- One follow-up feature for all five specification decisions; only `requiredExtensions: []` changes behaviour, everything else is documentation (2026-11-28).
- The old specs stay the contracts they were built against and get one line pointing to PROJ-16; `design.md` and `qa-report.md` stay unchanged (2026-11-28).
- `requiredExtensions: []` is rejected in every object, following the decided §4.1 ("omitted when no extensions are needed; when present, nonempty") (2026-11-28).
- Revision 2026-11-28: the superseding lines in the PROJ-3/4/15 specs are added by the human, because the factory may not change any `spec.md` (the spec is the contract). AC-10 now only states that the factory leaves the specs unchanged; its ID stays (2026-11-28).
