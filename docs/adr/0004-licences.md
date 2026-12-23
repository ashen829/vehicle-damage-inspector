# 4. Licences

Date: 2026-12-23

## Context
The product will be sold as closed software.

## Decision
- No AGPL or non-commercial models, weights, datasets or libraries in our code.
- Install `rfdetr`, never `rfdetr[plus]`, whose extra models use a different licence.
- LightGlue only with ALIKED, never the original SuperPoint weights. Pin a Git commit.
- CarDD is not used, even for testing, without its owner's written authorisation.
- Grafana, Loki and Tempo are AGPL. Run them only as separate, unmodified services, and never link, embed or patch them.

## Consequences
Each model card records the licence of its code, weights and data. A lawyer should confirm the AGPL position before customers are given access to any dashboard.
