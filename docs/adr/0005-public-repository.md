# 5. Public repository

Date: 2026-12-23

## Context
The plan assumed a private repository until release 1. The owner chose to publish it on 23 December 2026.

## Decision
- The repository is public. There is no licence file, so no reuse is granted.
- Protected branches and CodeQL are free for public repositories, so both are used.
- Never commit photos, weights, datasets, secrets, personal data, client names, contracts, or unfixed vulnerabilities in a live system.
- CI blocks the file types and secrets it can recognise. People must catch the rest in review.

## Consequences
Anything pushed must be treated as permanently published, even if deleted later. A leaked secret is replaced, not just removed. Pull requests from forks must never receive secrets.
