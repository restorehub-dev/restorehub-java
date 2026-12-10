# Changelog

## Unreleased

- Retries: 5xx and network errors are now retried only for GET/HEAD; 429 (non-plan) on any method. Matches the other Restore Hub SDKs.

## 1.0.0 - 2026-12-10

- First release. All 182 operations of the Restore Hub v1 API, generated from the OpenAPI spec.
- Resource namespaces per tag, Jackson models, auto-paging iterators (cursor and page).
- Retries on 429/5xx with `Retry-After` and exponential backoff.
- Typed exceptions, including `PlanLimitException` for plan and limit gates.
- Webhook signature verification (`X-RestoreHub-Signature`).
