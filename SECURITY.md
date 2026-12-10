# Security Policy

Report vulnerabilities privately to **security@restorehub.net** (or support@restorehub.net). Please do not open a
public issue. We aim to acknowledge within 3 business days.

Supported versions: the latest 1.x release.

If an API key or webhook secret leaks, revoke the key at https://restorehub.net/dashboard/api-keys and rotate the
webhook secret with `client.widget()` / `POST /servers/{id}/widget/webhook-secret` right away.
