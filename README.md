# Restore Hub Java SDK

[![CI](https://github.com/restorehub-dev/restorehub-java/actions/workflows/ci.yml/badge.svg)](https://github.com/restorehub-dev/restorehub-java/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/net.restorehub/restorehub-sdk.svg)](https://central.sonatype.com/artifact/net.restorehub/restorehub-sdk)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](https://github.com/restorehub-dev/restorehub-java/blob/main/LICENSE)

Official Java client for the [Restore Hub](https://restorehub.net) API: Discord verification, server backups and member restore.
Java 17+, built on `java.net.http` and Jackson. All 182 operations of the v1 API are covered.

## Install

```xml
<dependency>
  <groupId>net.restorehub</groupId>
  <artifactId>restorehub-sdk</artifactId>
  <version>1.0.0</version>
</dependency>
```

Gradle: `implementation("net.restorehub:restorehub-sdk:1.0.0")`

## Quickstart

Mint a key at https://restorehub.net/dashboard/api-keys and keep it in an environment variable.

```java
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import net.restorehub.sdk.*;

RestoreHubClient client = RestoreHubClient.builder()
        .apiKey(System.getenv("RESTOREHUB_API_KEY"))
        .build();

JsonNode me = client.apiKeys().getMe();                // scopes, plan, writesAllowed
JsonNode servers = client.servers().list();
JsonNode backup = client.backups().createBackups("SERVER_ID", Map.of());

// Auto-paging: fetches page after page, one request at a time
for (JsonNode member : client.members().listMembersAutoPaging("SERVER_ID", Map.of("limit", 100))) {
    System.out.println(member.get("id"));
}
```

Every method returns a Jackson `JsonNode`. Turn it into a model with `client.convert(node, WidgetConfig.class)`
(models live in `net.restorehub.sdk.model`). Request bodies accept any Jackson-serializable object (`Map`, record, POJO).

Namespaces follow the OpenAPI tags: `servers()`, `serverConfig()`, `members()`, `backups()`, `bots()`, `panels()`,
`teams()`, `widget()`, `oauthClients()`, `oauthProvider()`, `billing()`, `marketplace()`, `ads()`, `apiKeys()`,
`auditLog()` and more. `Operations.ALL` lists every operation with its HTTP method, path and Java method.

## Errors

| Exception | When |
|---|---|
| `ValidationException` | 400, `issues()` holds `details.issues` |
| `AuthenticationException` | 401, missing or bad key: do not retry |
| `PermissionException` | 403, `requiredScope()` names the scope the key lacks |
| `PlanLimitException` | 403/429 plan or limit gate: `code()`, `plan()`, `requiredPlan()`, `limitName()`, `limitValue()`, `limitCurrent()`, `upgradeUrl()`, `retryAfter()` |
| `NotFoundException` | 404 |
| `ConflictException` | 409, re-fetch state |
| `RateLimitException` | 429 |
| `ServerException` | 5xx |

All extend `ApiException` (`status()`, `code()`, `body()`, `details()`), which extends `RestoreHubException`.

## Retries

Up to 3 retries (`maxRetries`), honoring `Retry-After`, otherwise exponential backoff with jitter:

- 429 is retried on any method, except plan gates (`PLAN_READ_ONLY`, `FEATURE_NOT_AVAILABLE`, `MAX_*_REACHED`).
- 5xx and network errors are retried only for GET and HEAD, never for POST, PUT, PATCH or DELETE (writes are not idempotent).
- A `Retry-After` longer than `maxRetryWait` (default 60 s) is thrown instead of waited out.

## Webhooks

```java
String header = request.getHeader(Webhooks.SIGNATURE_HEADER); // X-RestoreHub-Signature
JsonNode event = Webhooks.constructEvent(secret, rawBodyBytes, header); // throws WebhookVerificationException
```

Verify the raw body, before JSON parsing. Default timestamp tolerance is 300 s. Events can arrive twice or out of
order: de-duplicate on `id`. A Spring Boot filter is in [`examples/spring-boot-webhook`](examples/spring-boot-webhook).

## Sign in with Restore Hub (OAuth 2 / OIDC)

The OAuth provider (`https://api.restorehub.net/api/oauth2`) is not part of `/api/v1` and takes no API key, so this
SDK does not wrap its token, userinfo and revoke endpoints. Use a standard OAuth library pointed at the discovery
document `https://api.restorehub.net/api/oauth2/.well-known/openid-configuration`:

- **Spring Security OAuth2 Client:** `spring.security.oauth2.client.provider.restorehub.issuer-uri=https://api.restorehub.net/api/oauth2`
  with a registration using `authorization_code`, scopes `openid,profile`.
- **Nimbus OAuth 2.0 SDK with OpenID Connect** (`com.nimbusds:oauth2-oidc-sdk`): `OIDCProviderMetadata.resolve(new Issuer(...))`,
  then `TokenRequest` for the code exchange and refresh, and `TokenRevocationRequest` for `/revoke`.

Use PKCE `S256` (required for public clients). Register clients with `client.oauthClients()`.

## Regenerating

Resources, models and `Operations` are generated from `spec/openapi.json`:

```bash
python3 tools/generate.py
mvn verify
```

## License

MIT. See [LICENSE](LICENSE).
