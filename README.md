# Özerler Mermer ERP Platform

Server-rendered ERP for quarry, factory, workshop, site, sales, purchasing, and accounts. The shape below is the architecture. Setup, deployment, and environment details live in `docs/`.

## Stack

Java 25, Spring Boot 4.2, Spring Security 7, Hibernate 7, and PostgreSQL 16. Schema changes are Flyway only. Hibernate validates the schema and does not create or alter it. The UI is Thymeleaf, Tailwind, HTMX, and Alpine, with one shared data grid. Configuration is YAML profiles. There is no `.env` file.

## Layers

Code is packaged by layer under `com.ozerler.marble`.

| Layer | Role |
| :--- | :--- |
| `controller` | HTTP, pages, and JSON. No business rules. |
| `service` | Business rules and transactions. Does not return JPA entities. |
| `repository` | Persistence. |
| `dto` | Request and response shapes. |
| `config` | Security, session, and application wiring. |
| `storage` | Object storage behind one S3 client. |

Constructors inject dependencies. Money is `BigDecimal`.

## Runtime

```mermaid
flowchart LR
  browser[Browser]
  app[Spring Boot]
  pg[PostgreSQL]
  objectStore[Object store]

  browser --> app
  app --> pg
  app --> objectStore
```

The browser talks only to the application. PostgreSQL holds business data and HTTP sessions. Files sit in one private bucket. The application writes them through the S3 API.

Attachments can be downloaded with a short-lived signed URL. Images inside notes and descriptions are stored as stable application paths, and the application streams those bytes. Both flows use the same bucket and the same storage client.

## Schema

Each change is a new Flyway version. A version that has already been applied is left as it is. A later script corrects the database. Audit columns on business tables store the acting user's email, not a numeric id.
