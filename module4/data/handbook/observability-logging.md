---
id: observability-logging
title: Observability and Logging
category: operations
owner: Platform Reliability Team
version: "2.0"
updated: 2026-01-15
tags: [logging, metrics, slo, alerts, pii, retention]
---

# Observability and Logging

## Logs

- Applications write logs as JSON to standard output. Every record contains `timestamp`, `level`, `service`, `trace_id` and `message`.
- Levels: `ERROR` means a human must look at it; `WARN` means a recoverable problem; `INFO` is for business events; `DEBUG` is off in production.
- **Personal data must never be logged.** Mask the national ID (IIN), phone numbers, card numbers and e-mail addresses.
  Log a customer id instead.

## Retention

Logs are kept for **30 days** in the searchable hot storage. After that they are archived to cold object storage
for **1 year** and then deleted. Audit logs of the payment service are kept for 5 years.

## Metrics and dashboards

Services expose Prometheus metrics. Every service has a Grafana dashboard named `svc-<service-name>` that shows the four
golden signals: latency, traffic, errors and saturation.

## Service level objectives

- Tier-1 services have an availability SLO of **99.9% per calendar month**. This leaves an error budget of about
  43 minutes of downtime per month.
- Tier-2 services have an SLO of 99.5% (about 3.6 hours per month).
- When more than 50% of the monthly error budget is spent, the team pauses risky releases until the budget recovers.

## Alerts

- Page a human only for symptoms that customers feel (error rate, latency, failed payments), not for causes such as high CPU.
- Every alert links to a runbook. An alert without a runbook is not accepted into production.
- Noisy alerts that were ignored twice are reviewed in the next on-call handover.
