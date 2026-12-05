---
id: runbook-kafka-consumer-lag
title: "Runbook: Kafka Consumer Lag"
category: runbook
owner: Data Platform Team
version: "1.1"
updated: 2026-02-19
tags: [runbook, kafka, consumer-lag, dlq, offsets]
---

# Runbook: Kafka Consumer Lag

Use this runbook when the alert `KafkaConsumerLagHigh` fires. The alert triggers when the lag of a consumer group is above
**50,000 messages for 10 minutes**.

## What to check first

1. Is the consumer running? Check the number of ready pods of the consuming service.
2. Look at the lag per partition. If one partition has a huge lag and the others are zero, a single "poison" message is probably blocking it.
3. Was there a traffic peak or a deployment? A peak usually clears itself, a blocked partition does not.

Show the lag of a group:

```bash
kafka-consumer-groups.sh --bootstrap-server kafka.internal:9092 --describe --group orders-processor
```

## Slow consumers

The topic `orders.events` has **12 partitions**. You can scale the consumer deployment up to 12 pods; more pods than
partitions will stay idle. Scale with:

```bash
kubectl -n orders scale deployment/orders-processor --replicas=12
```

## Poison messages

A message that fails processing is retried 3 times and then sent to the dead-letter topic `orders.events.dlq`.
If the DLQ grows, inspect the messages and open a ticket for the owning team. Do not delete messages from the DLQ.

## Resetting offsets

Resetting offsets can lose or duplicate business events. Do it only with the written approval of the service owner,
and only after the consumers are stopped. The dry run is always the first step:

```bash
kafka-consumer-groups.sh --bootstrap-server kafka.internal:9092 --group orders-processor \
  --topic orders.events --reset-offsets --to-latest --dry-run
```

## Escalation

If the lag keeps growing after scaling, page the Data Platform on-call engineer.
