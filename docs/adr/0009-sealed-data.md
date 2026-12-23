# 9. Sealed data

Date: 2026-12-23

## Context
Sealed inspections never change, yet comparison re-runs pickup photos with a newer model, people ask for corrections, and privacy requests ask for deletion.

## Decision
- Results of a re-run belong to the comparison. The sealed inspection's own findings stay as they were.
- A correction creates a new version linked to the old one.
- The job key is `inspection_id + photo set hash + model_version`, so a recapture is processed and a repeated message is not.
- Only the retention job deletes. An approved privacy request schedules a deletion in that job, and legal hold blocks it.
- A deletion leaves a record of what was removed, when and why, without personal data. `/verify` then answers "deleted", not "changed".
- **Signature in release 1:** a typed name and a confirmation tick, stored with server time and the hash of what was shown.

## Consequences
The audit log must hold identifiers, not names, or its hash chain would block lawful deletion. The signature is not a certified e-signature. A lawyer must confirm its weight, and when legal hold may override a deletion request.
