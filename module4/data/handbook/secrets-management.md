---
id: secrets-management
title: Secrets Management
category: security
owner: Information Security Team
version: "1.5"
updated: 2026-02-27
tags: [secrets, vault, rotation, leak, gitleaks]
---

# Secrets Management

A secret is a password, an API key, a token, a private key, or any other value that gives access to a system.

## Where secrets live

- Production and staging secrets are stored only in **HashiCorp Vault**. Services read them at startup through the Vault agent.
- Secrets must never be committed to git, written to chat, or placed in tickets, even in private repositories.
- On a developer machine, secrets may be kept in a local `.env` file. This file must be listed in `.gitignore`.
- The pre-commit hook `gitleaks` scans every commit. Do not bypass it with `--no-verify`.

## Rotation

| Secret type | Rotation period |
|-------------|-----------------|
| Database credentials | dynamic, Vault issues them with a TTL of 24 hours |
| Third-party API keys | every **90 days** |
| Service-to-service tokens | every 30 days, automatic |
| TLS certificates | every 12 months, renewal starts 30 days before expiry |

## Requesting access

Access to a secret path in Vault is requested in the Jira project `ITSEC`. The owner of the service approves the request,
and access is granted for the shortest useful period. Access is reviewed every quarter.

## If a secret leaks

If you accidentally committed a password or a key:

1. Revoke or rotate the secret **within 1 hour**. Removing the commit from git history is not enough, because the value is already exposed.
2. Write to security@nimbus.example and open an `ITSEC` ticket with the repository, the commit, and the time of exposure.
3. Check the access logs of the affected system for suspicious use during the exposure period.
4. Add a short note to the incident record so the lesson is shared.
