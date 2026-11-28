# Test keys – TEST ONLY, never use in production

These two P-256 key pairs are **published test fixtures** of off-core (PROJ-6). Their private keys
are public knowledge; anything signed with them proves nothing. Never trust them in a real trust
policy and never use them to sign real reports.

- `test-key-1.json`: the signing key of the tests.
- `test-key-2.json`: the "wrong key" pair (a valid key that is not the expected one).

They replace the example key of the specification until official test keys are published
([off-specification#17](https://github.com/open-fitness-framework/off-specification/issues/17)).
No other private key is committed to this repository.
