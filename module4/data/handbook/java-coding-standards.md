---
id: java-coding-standards
title: Java Coding Standards
category: engineering
owner: Engineering Excellence Guild
version: "2.4"
updated: 2026-01-30
tags: [java, spring-boot, style, testing, logging]
---

# Java Coding Standards

## Platform

- New services use **Java 21 (LTS)** and Spring Boot 3.x. Existing services on Java 17 must move to 21 before March 2027.
- Build tool: Gradle with the Kotlin DSL. Dependency versions are managed in the shared version catalog.
- Package names follow `kz.nimbus.<service>.<layer>`.

## Formatting

The code is formatted with **Spotless** using the Google Java Style. The build fails when the code is not formatted,
so run `./gradlew spotlessApply` before committing. Do not disable Spotless for a file.

## Design rules

- Use constructor injection. Field injection with `@Autowired` is forbidden.
- Do not use `Optional` as a field type or as a method parameter.
- Data access uses Spring Data JDBC or `JdbcClient`. JPA is allowed only with an approved architecture decision record.
- Exceptions are never swallowed. Either handle them with a clear action or let them propagate. An empty `catch` block fails the review.

## Logging

Use SLF4J. `System.out` and `printStackTrace()` are forbidden. Log messages use parameter placeholders
(`log.info("Order {} paid", orderId)`), not string concatenation. Do not log personal data (see the Observability and Logging guide).

## Testing

- New and changed code must have **at least 80% line coverage**; the JaCoCo gate in CI enforces it.
- Test methods are named `method_condition_expectedResult`, for example `charge_cardExpired_throwsPaymentDeclined`.
- Unit tests must not need a network or a database. Use Testcontainers for integration tests.
- Never disable or delete a failing test to make the build pass; fix the cause.
