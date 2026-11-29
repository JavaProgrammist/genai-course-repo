---
id: runbook-payment-service
title: "Runbook: Payment Service Timeouts"
category: runbook
owner: Payments Team
version: "1.2"
updated: 2026-03-08
tags: [runbook, payments, timeouts, acquirer, failover, kubernetes]
---

# Runbook: Payment Service Timeouts

Use this runbook when the alert `PaymentApiLatencyHigh` or `PaymentFailureRateHigh` fires for `payment-api`.
Payments are a tier-1 service, so treat a confirmed outage as SEV1.

## Symptoms

- Customers see "Payment is taking too long" and the checkout does not finish.
- The Grafana dashboard `svc-payment-api` shows p95 latency above 3 seconds, or the failure rate above 5%.

## First checks

1. Open the dashboard `svc-payment-api` and look at the panel "Acquirer call latency".
   If only the acquirer calls are slow, the problem is outside our system.
2. Check the database connection pool. The pool of `payment-api` is limited to **40 connections**; usage above 90% means saturation.
3. Check whether a deployment finished in the last 30 minutes. If yes, roll back first and investigate later.

## Restart the service

If the pods are unhealthy or the pool is saturated, restart the deployment:

```bash
kubectl -n payments rollout restart deployment/payment-api
kubectl -n payments rollout status deployment/payment-api --timeout=300s
```

## Switch to the secondary acquirer

When the primary acquirer gateway (AcqGate) is slow or down for more than 5 minutes, enable the failover flag:

```bash
nimbusctl flag set payments.acquirer.secondary.enabled true --env prod
```

New payments then go through the secondary acquirer. The fee is higher, so disable the flag as soon as AcqGate recovers.
Inform the Payments team lead when you enable it.

## Stuck transactions

The job `reconcile-pending` runs every 10 minutes and settles payments that stayed in the state `PENDING`.
After an incident run it manually once to make sure that no customer was charged without an order.

## Escalation

If the problem is not solved in 15 minutes, page the Payments team lead through PagerDuty (service `payments-lead`).
