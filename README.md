[![Java 21 Maven CI](https://https://github.com/actions/workflows/ci.yml/badge.svg)](https://https://github.com/actions/workflows/ci.yml)

# High-Concurrency Payment & Webhook Engine

A production-grade payment processing and asynchronous webhook microservice built with **Java 21**, **Spring Boot**, **Azure SQL / SQL Server**, **Redis**, and **Apache Kafka**. Designed to guarantee zero duplicate charges under network retries and resilient webhook ingestion under downstream database pressure.

## Architecture Overview

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant API as Payment API (Spring Boot)
    participant Redis as Redis (Idempotency Lock & Cache)
    participant DB as SQL Server (Ledger & Optimistic Lock)
    participant Kafka as Apache Kafka (KRaft)
    participant Worker as Webhook Consumer

    Client->>API: POST /api/v1/payments (Idempotency-Key)
    API->>Redis: SETNX idempotency:payment:{key} (TTL 30s)
    alt Key Already Exists
        Redis-->>API: Cached JSON or IN_PROGRESS
        API-->>Client: 200 OK (X-Idempotency-Replay: true) or 409 Conflict
    else Lock Acquired
        API->>DB: @Transactional Insert Payment + Audit Log
        DB-->>API: Committed
        API->>Redis: Cache Final Response (TTL 24h)
        API-->>Client: 201 Created
    end

    Note over Client,Worker: Asynchronous Gateway Callback Flow
    Client->>API: POST /api/v1/webhooks/provider (HMAC Signature)
    API->>Kafka: Publish to payment-webhooks
    API-->>Client: 202 Accepted (<50ms)
    Kafka->>Worker: Consume Event
    Worker->>DB: Optimistic Lock (@Version) Update + Append Audit Log
```

## Key Engineering Highlights
* **Distributed Idempotency (`Redis SETNX` + Response Caching):** Prevents double-charging during client timeouts or race conditions. Concurrent in-flight duplicates receive `409 Conflict`, while completed retries receive the cached `200 OK` response without hitting the database.
* **Decoupled Webhook Ingestion (`Apache Kafka`):** Validates incoming provider signatures and publishes payloads immediately (`202 Accepted`) so gateway callbacks never time out.
* **Exponential Backoff & Dead-Letter Queue (`@RetryableTopic`):** Automatically retries transient failures (`2s -> 4s`) across dedicated retry topics before routing poison messages to `payment-webhooks-dlt`.
* **Immutable Audit Trail & Optimistic Locking (`SQL Server` + `Flyway`):** Every state transition (`INITIATED` -> `CAPTURED` / `FAILED`) is recorded in an append-only `payment_audit_logs` table alongside `@Version` concurrency control.

## Tech Stack
* **Language & Framework:** Java 21, Spring Boot, Spring Data JPA, Spring Kafka, Spring Data Redis
* **Database & Migrations:** SQL Server 2022 (Azure SQL compatible), Flyway
* **Infrastructure:** Docker Compose (SQL Server, Redis 7, Kafka 3.8 KRaft)

## Quick Start (One-Command Infrastructure)

1. **Start SQL Server, Redis, and Kafka:**
   ```bash
   docker compose up -d
   ```
2. **Create the database:**
   ```bash
   docker exec -it payment-sqlserver /opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P "YourStrong@Password123" -C -Q "CREATE DATABASE payment_engine;"
   ```
3. **Run the Spring Boot application:**
   ```bash
   ./mvnw spring-boot:run
   ```

## API Endpoints

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/payments` | Create a payment (requires `Idempotency-Key` header) |
| `GET` | `/api/v1/payments/{id}` | Fetch current payment state |
| `GET` | `/api/v1/payments/{id}/audit` | Retrieve immutable state transition history |
| `POST` | `/api/v1/webhooks/provider` | Ingest gateway webhook (`X-Webhook-Signature` required) |

## Concurrency Benchmark (`load-test.ps1`)
Firing **50 concurrent requests** with an identical `Idempotency-Key` (`load-test-383354823`):
* **1** payment committed (`201 Created`, `X-Idempotency-Replay: false`)
* **49** duplicate requests served directly from Redis cache (`200 OK`, `X-Idempotency-Replay: true`)
* **0** duplicate rows in SQL Server

```text
Firing 50 concurrent payment requests with Idempotency-Key: load-test-383354823...

--- Concurrency Test Results ---

Count Name      
----- ----
    1 201, false
   49 200, true
```


