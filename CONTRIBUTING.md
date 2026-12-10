# Contributing

1. Java 17 and Maven 3.9+.
2. `mvn verify` must pass. Tests use a localhost stub server and never touch the network.
3. Do not edit `src/main/java/net/restorehub/sdk/resources/`, `model/` or `Operations.java` / `GeneratedClient.java`
   by hand. Update `spec/openapi.json` and run `python3 tools/generate.py`, then commit spec and output together.
4. Hand-written code (client, errors, pagination, webhooks) lives in `src/main/java/net/restorehub/sdk/`.
5. Add a `CHANGELOG.md` entry under "Unreleased".

Please never include real API keys, webhook secrets or Discord tokens in issues, tests or commits.
