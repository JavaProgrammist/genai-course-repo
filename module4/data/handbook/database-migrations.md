---
id: database-migrations
title: Database Migrations
category: engineering
owner: Data Platform Team
version: "1.3"
updated: 2025-12-09
tags: [database, flyway, migration, postgresql, schema]
---

# Database Migrations

Schema changes are applied with Flyway when the service starts, so every change is versioned in git.

## Naming and content

- Migration files are named `V<yyyyMMddHHmm>__short_description.sql`, for example `V202603041015__add_refund_reason.sql`.
- A migration that has been applied in any shared environment is **immutable**. Never rename or edit it;
  Flyway checks the checksum and the service will refuse to start. Fix a mistake with a new migration.
- Migrations only move forward. There are no down scripts; rollback means a forward fix.

## Safe changes (expand and contract)

Deployments are rolling, so the old and the new version of the service run at the same time. Because of this:

1. **Expand:** add the new column or table, nullable or with a default. Deploy code that writes both the old and the new structure.
2. **Migrate:** copy existing data in batches of at most 10,000 rows.
3. **Contract:** remove the old column in a later release, at least one release after the code stopped using it.

Never drop or rename a column in the same release that stops using it.

## Large tables

Changes on a table with more than **10 million rows** (index creation, type change, new column with a default) need a
review from the Data Platform Team. Create indexes with `CREATE INDEX CONCURRENTLY` and set `lock_timeout` to 5 seconds
so a blocked migration fails fast instead of blocking production traffic.

## Approvals

A migration that drops data, or touches a table owned by another team, needs approval from the owner of that table
in addition to the normal code review.

## Timeouts

A migration must finish within 5 minutes. Longer operations are split or run as a separate background job.
