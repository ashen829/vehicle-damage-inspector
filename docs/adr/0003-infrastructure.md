# 3. Infrastructure

Date: 2026-12-23

## Context
Everything must start with one command locally. The plan says both "Compose on the first production host" and "managed services in production".

## Decision
- RabbitMQ with quorum queues: enough for this load and simpler than Kafka.
- Any S3-compatible storage, with SeaweedFS locally. MinIO's community repository is archived.
- Gotenberg turns one HTML template into both the screen and PDF report.
- OpenTelemetry, Prometheus, Grafana, Loki and Tempo for monitoring.
- Local ports are configurable and listen on 127.0.0.1 only.
- Production hosting is **not decided**. Decide before phase 6, or before the pilot if that comes first.

## Consequences
Code must not assume a host: every address and credential comes from configuration. The recovery target of 15 minutes of lost data needs continuous database log archiving, which must weigh in the hosting choice.
