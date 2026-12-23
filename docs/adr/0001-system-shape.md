# 1. System shape

Date: 2026-12-23

## Context
One developer builds and runs this. Rental, leasing and insurance share one core.

## Decision
- One modular Spring Boot application and one Python AI worker, in one repository.
- Modules use each other's public interfaces or domain events, never each other's tables. A Spring Modulith test enforces this.
- The worker has no database access. It receives jobs and returns results as versioned JSON messages.
- Jobs and webhooks go through an outbox table written in the same transaction as the data change.

## Consequences
There is little to operate, and a module can be split out later. The whole backend deploys together, so one bad release affects every module.
