# off-core

off-core is the shared Java library of the [Open Fitness Framework (OFF)](https://github.com/open-fitness-framework/off-specification) reference implementation. Everything that must behave identically across the [off-engine](https://github.com/open-fitness-framework/off-engine), [off-catalogue](https://github.com/open-fitness-framework/off-catalogue) and [off-evaluator](https://github.com/open-fitness-framework/off-evaluator) lives here. Other tools and agents can embed it too.

off-core provides:

- **the data model:** immutable types for all OFF objects, with strict JSON parsing, typed values, exact decimal comparison and validation of every specification rule;
- **canonicalisation and digests:** RFC 8785 JCS for parameter equality, SHA-256 artifact digests, and an artifact resolver interface with in-memory and local-directory implementations;
- **signatures:** building report credentials (VC 2.0, ES256 JWS) through a pluggable signer, and strict verification with keys taken only from the trust policy;
- **trust and definitions:** trust policy matching, the combination of profile and policy evidence constraints, generic checks of assertion definitions, and a plug-in interface for definition-specific semantics;
- **deterministic evaluation:** the specification's evaluation procedure as a pure function, from an evaluation request to a fitness decision with complete traces;
- **producer helpers** that prevent invalid reports, requests and profiles;
- **a conformance adapter** that lets [off-conformance](https://github.com/open-fitness-framework/off-conformance) test the library.

off-core contains no network code and no domain-specific checks. The first version covers the OFF core; objects that declare an extension are rejected with UNSUPPORTED_EXTENSION.

**License:** [Apache License 2.0](LICENSE).

**Status:** not yet implemented. See the [briefing](docs/briefing.md) for the planned scope.

## Conformance adapter

The module `off-conformance-adapter` is the CLI that the [off-conformance](https://github.com/open-fitness-framework/off-conformance) suite runs (PROJ-13). Build it and run a sample case:

```sh
./mvnw -B package
off-conformance-adapter/bin/off-conformance-adapter info --out info.json
off-conformance-adapter/bin/off-conformance-adapter evaluate \
  --case off-conformance-adapter/src/test/resources/cases/evaluate-appendix-a --out decision.json --pretty
```

Commands: `evaluate|verify|validate|sign --case <dir> --out <file>` and `info --out <file>`, each optionally with `--pretty`. The result is written only to `--out` (JCS JSON; `sign` writes the JWS); stdout stays empty. Exit codes: `0` result written, `2` usage error or invalid case content, `3` internal error. The case layout it reads is proposed in [off-conformance#3](https://github.com/open-fitness-framework/off-conformance/issues/3); details in [the design](features/PROJ-13-conformance-adapter/design.md).
