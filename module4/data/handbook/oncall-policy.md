---
id: oncall-policy
title: On-Call Policy
category: process
owner: Platform Reliability Team
version: "2.1"
updated: 2026-02-10
tags: [on-call, rotation, escalation, compensation, pagerduty]
---

# On-Call Policy

This policy describes how Nimbus engineers take part in the on-call rotation for production services.

## Rotation

- The rotation is weekly. A shift starts every Tuesday at 10:00 Asia/Almaty time and ends the next Tuesday at 10:00.
- Every rotation has a **primary** and a **secondary** engineer. The secondary takes over when the primary cannot respond.
- An engineer may be on call for at most two consecutive weeks. After that a gap of at least four weeks is required.
- New engineers shadow two full rotations before they become primary. During shadowing they receive pages but do not act alone.

## Handover

The outgoing primary writes a handover note in the `#oncall-handover` channel before the shift ends. The note lists
open incidents, risky deployments planned for the next week, and alerts that were noisy. The incoming engineer
confirms the note with a thumbs-up reaction.

## Escalation

1. A page goes to the primary engineer through PagerDuty.
2. If the primary does not acknowledge within **10 minutes**, PagerDuty pages the secondary automatically.
3. If the secondary does not acknowledge within another 10 minutes, the engineering manager of the owning team is paged.
4. For a SEV1 incident the incident commander may skip steps and page any engineer directly.

## Swapping shifts

Shifts can be swapped by creating a PagerDuty override at least 48 hours before the shift starts. The team lead
approves the swap in the same PagerDuty request. A swap made less than 48 hours ahead needs the engineering manager.

## Compensation

- Every on-call week is paid with a stipend of **150,000 KZT**.
- The engineer also gets one day off in lieu, which must be taken within 30 days after the shift.
- Time spent on incidents between 22:00 and 07:00 counts as overtime and is compensated with extra rest hours.
