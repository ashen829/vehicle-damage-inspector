# 10. Claim rules

Date: 2026-12-23

## Context
The plan's rules overlapped, and its claim states had no path for a reviewer's rejection or a renter who never replies.

## Decision
The first matching rule wins:

1. No sealed pickup inspection: inspect only, never claim new damage.
2. Any `UNCERTAIN` finding or unusable position: send to a reviewer.
3. Every `NEW` or `WORSENED` finding is within the wear allowance: record, no charge.
4. Any `NEW` or `WORSENED` finding: open a claim.
5. Otherwise: close with no charge. Automatic closing is off until a client turns it on in phase 5.

| From | To | When |
| --- | --- | --- |
| `OPEN` | `UNDER_REVIEW` | A reviewer takes it |
| `UNDER_REVIEW` | `NOTIFIED` | A named reviewer approves the charge |
| `UNDER_REVIEW` | `DISMISSED` | A reviewer rejects it, with a reason |
| `NOTIFIED` | `ACCEPTED` or `DISPUTED` | The renter answers before the deadline |
| `NOTIFIED` | `SETTLED` | The deadline passes; recorded as "no response", never as accepted |
| `ACCEPTED` | `SETTLED` | The result is sent to the client |
| `DISPUTED` | `UNDER_REVIEW` | A reviewer who has not decided this claim takes it |

Every other change is rejected and logged. `SETTLED` always checks that a named human approval exists for the current price lines. The deadline is set per client; 14 days is a placeholder.

## Consequences
A client needs at least two reviewers to handle disputes. What happens when every reviewer has already decided is open, and must be settled in phase 3. A lawyer must confirm the deadline and settling without a reply.
