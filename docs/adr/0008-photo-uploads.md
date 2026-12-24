# 8. Photo uploads

Date: 2026-12-23

## Context
Phones upload straight to storage, so the API never sees the bytes arrive. A signed URL could also be used twice to replace a photo.

## Decision
- The phone sends the SHA-256 when it asks for a URL, and the URL is signed for that checksum and size.
- Storage refuses to overwrite an existing key.
- After upload, the server reads the stored file, computes the hash itself, and checks size and real type. Only then is the photo accepted.
- The accepted original is kept byte for byte. Re-encoding and metadata removal apply only to copies.

## Consequences
The evidence claim is "unchanged since the server accepted it".

**Confirmed on 24 December 2026:** SeaweedFS 4.59 enforces the checksum, the size and the overwrite block, also when uploads race. `infra/smoke.py` checks this in CI. Run the same checks against any other storage service before using it. If one fails, uploads must go to a temporary area and the server copies accepted files to a locked one.
