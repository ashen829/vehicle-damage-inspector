# 13. Tenant in Keycloak

Date: 2026-12-24

## Context
[Record 7](0007-login-and-links.md) chose one shared realm where each token carries exactly one tenant, and left the method to this pull request. Keycloak offers a user attribute, or its Organizations feature.

## Decision
- Each staff account has one `tenant_id` attribute, copied into the access token. Only an administrator can set it, and it is required.
- Each API client has its tenant fixed in its own settings.
- Staff roles are `tenant_admin`, `inspector`, `reviewer` and `auditor`. API clients get none of them, so a machine can never decide a claim.
- Apps log in through the browser with PKCE. Password login by API is off.
- Access tokens last 5 minutes and name `inspector-api` as their audience, which the backend must check.

## Consequences
Organizations lets one person belong to several, which would break "exactly one tenant". Someone who works for two companies needs two accounts. Revisit when a client asks for single sign-on in release 2.

Whoever administers the realm can move a user to another tenant, so that access must be rare, protected by a second factor, and logged. `infra/keycloak/inspector-realm.json` is for development only: production needs its own settings.
