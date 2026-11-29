---
id: deployment-process
title: Deployment Process
category: process
owner: Delivery Platform Team
version: "3.2"
updated: 2026-03-04
tags: [deployment, release, canary, rollback, freeze]
---

# Deployment Process

All services are deployed with the `nimbusctl` command line tool through the CI/CD pipeline.

## Deployment windows

- Production deployments are allowed **Monday to Thursday**.
- A weekly freeze starts on Friday at 14:00 and lasts until Monday 09:00. Weekends are always frozen.
- The yearly release freeze runs from **December 20 to January 5**. Only hotfixes are allowed in this period.

## Approvals

A production deployment needs two things: a green CI pipeline and one approval from a code owner of the service
in the deployment request. The author of the change cannot approve their own deployment.
A hotfix during a freeze additionally needs approval from the on-call lead and must be linked to an incident or a Jira ticket.

## Canary rollout

Every production deployment is rolled out gradually:

1. 10% of the traffic for 15 minutes.
2. 50% of the traffic for 15 minutes.
3. 100% of the traffic.

The pipeline compares the canary with the stable version. If the HTTP 5xx error rate is higher than **2% over 5 minutes**,
the pipeline performs an automatic rollback and notifies the service channel.

## Manual rollback

To go back to the previous version at any moment, run:

```bash
nimbusctl rollback payment-api --to previous
```

The rollback takes about 3 minutes. After a rollback the team must create a ticket that explains the cause.

## After the deployment

The author watches the service dashboard for 30 minutes after the rollout reaches 100% and posts a short
confirmation in the team channel.
