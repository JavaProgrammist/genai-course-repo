---
id: code-review-guidelines
title: Code Review Guidelines
category: engineering
owner: Engineering Excellence Guild
version: "1.8"
updated: 2025-11-18
tags: [code-review, pull-request, merge, approvals]
---

# Code Review Guidelines

Code review keeps quality high and spreads knowledge. These rules apply to every repository at Nimbus.

## Pull request size

- A pull request should change at most **400 lines** (generated code and lock files excluded).
- Larger changes must be split into a series of smaller pull requests, or the author must agree on a review plan with the reviewers before starting.
- One pull request should solve one problem. Refactoring and behaviour changes go to separate pull requests.

## Review speed

- The first review is expected within **1 business day**.
- Hotfix pull requests are reviewed within 4 working hours.
- If nobody reviews the pull request in time, the author asks in the team channel; the team lead assigns a reviewer.

## Approvals

- Tier-1 services (payments, login, ledger) need **2 approvals**, and one of them must come from a code owner.
- All other services need 1 approval.
- The author cannot approve or merge a pull request that has no approval. Approvals are dismissed when new commits are pushed.

## Writing comments

Start each comment with a label so that the author knows how to react:

- `blocking:` must be fixed before the merge.
- `question:` the reviewer wants to understand, no change is required.
- `nit:` a small style remark that the author may ignore.
- `praise:` something that was done well. Please use it often.

## Merging

Use **squash merge** and write the commit message in the Conventional Commits format, for example
`fix(payment): retry acquirer call on timeout`. The pull request title becomes the commit subject.
