---
id: incident-response
title: Incident Response Process
category: process
owner: Platform Reliability Team
version: "3.0"
updated: 2026-01-22
tags: [incident, severity, sev1, postmortem, status-page]
---

# Incident Response Process

An incident is any unplanned event that degrades a production service for customers.

## Severity levels

| Level | Definition | Response time |
|-------|------------|---------------|
| SEV1 | Full outage of payments or login, or risk of data loss | acknowledge within **5 minutes**, 24/7 |
| SEV2 | A major feature is degraded for many customers | acknowledge within 15 minutes, 24/7 |
| SEV3 | Minor problem with a workaround | handled on the next business day |

If you are unsure between two levels, choose the higher one. The level can be lowered later.

## Roles

- **Incident Commander (IC)** coordinates the work, decides on rollbacks, and is the only person who changes the severity.
  The primary on-call engineer is the IC until they hand the role over explicitly.
- **Communications Lead** posts updates on the status page and informs customer support.
- **Operations Lead** runs the technical investigation and the commands.

## During the incident

1. Open a dedicated channel named `#inc-YYYYMMDD-short-name`, for example `#inc-20260315-payment-timeouts`.
2. The IC posts the current status in the channel every 15 minutes for SEV1 and every 30 minutes for SEV2.
3. For SEV1 the Communications Lead updates the public status page every 30 minutes until the incident is resolved.
4. Prefer rollback over a forward fix when a recent deployment is the likely cause.

## Postmortem

- A blameless postmortem is required for every SEV1 and SEV2 incident.
- The draft must be written within **5 business days** after the incident is resolved.
- The postmortem review meeting is held within 10 business days. The goal is to find causes in the system, not to blame people.
- Action items are tracked in the Jira project `REL` and must have an owner and a due date of at most 30 days.
