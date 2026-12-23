# 7. Login and links

Date: 2026-12-23

## Context
Staff log in, but renters do not have accounts. Renters still need to capture photos, see a claim and dispute it.

## Decision
- One shared Keycloak realm. Each staff or API token carries exactly one tenant. PR 8 chooses how Keycloak supplies it.
- Staff need a second factor from phase 1.
- Renters use signed link tokens that carry the tenant, one inspection or claim, the allowed actions and an expiry.
- Capture links last 30 minutes. Claim links last until the dispute deadline. Both can be revoked.
- The token sits in the part of the URL after `#`, which browsers do not send to servers, so it stays out of access logs.

## Consequences
"The tenant comes from the token" holds for renters too. Anyone holding a link can use it, so links are narrow and short. One realm means a Keycloak fault affects every client; a client that needs full separation would need a new record.
