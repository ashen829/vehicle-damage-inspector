# 12. Pilot gate

Date: 2026-12-23

## Context
Phase 3 "can already be piloted", but backups and alerts were planned for phase 6, and some privacy work had no phase.

## Decision
No real customer data enters the system until all of these exist:

- Backups, with a restore that has been tested
- Retention job, legal hold, export and deletion
- Second factor for staff, and the sealing key in a key store
- Basic alerts, an incident runbook and a contact list
- Written privacy risk assessment, privacy notice and client contract, reviewed by a lawyer

An outside penetration test is still required before the first paying client. Photos for training need separate written permission.

## Consequences
Phase 3 grows, but a pilot cannot start unsafely. Showing at most 0.1% wrong charges needs about 3,000 inspections with no error, so agree before phase 6 what a smaller pilot can prove.
