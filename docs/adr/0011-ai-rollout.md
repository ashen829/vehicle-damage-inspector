# 11. AI rollout

Date: 2026-12-23

## Context
Phase 3 blurs faces and plates with a ready-made model, but the AI worker was planned for phase 4.

## Decision
- Phase 3 builds a minimal worker that only blurs, using the real message contract. Phase 4 adds damage models to it.
- If blurring fails, the photo is held back from reports. The unblurred original is never used instead.
- Every finding stores its model version. New models run in shadow mode first, and rollback is a configuration change.
- Containers on a Mac use the CPU only. Speed targets are measured on the production GPU.

## Consequences
The message contract is tested one phase earlier. The blur model needs its own licence check and model card in phase 3.
