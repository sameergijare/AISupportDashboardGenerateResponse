# AI Customer Support Ticket Dashboard

A multi-tenant Spring Boot application for customer-support ticket classification and AI-assisted reply drafting. The web dashboard gives support teams an overview of their queue, classification confidence, priority distribution, and ticket details.

## Features

- **Support overview:** ticket totals, tickets needing attention, high/urgent tickets, and AI-classified ticket counts.
- **Classification dashboard:** category breakdowns and confidence groups to help identify classifications that may need human review.
- **Ticket queue:** search tickets and filter by status, classification, or priority; open a ticket to review its customer, latest message, AI draft, and assignment.
- **Tenant-aware data:** dashboard requests use an `X-Tenant-ID` header and return tickets for that tenant.
- **Protected workspace:** sign-in and CSRF-protected sign-out guard dashboard access.
- **AI support:** LangChain4j connects to a local Ollama chat model for reply generation. A local MiniLM embedding model supports knowledge and classification workflows.
- **Demo data:** on first startup, the application seeds example tickets for `uk-retail-test-ltd` if that tenant has no tickets.

## Technology

- Java 25
- Spring Boot 4.1.1, Spring MVC, Spring Security, Thymeleaf, and Spring Data JPA
- PostgreSQL with the pgvector extension
- LangChain4j, Ollama (`qwen2.5:0.5b`), and the bundled MiniLM embedding model
- Maven Wrapper

## Requirements

- JDK 25
- PostgreSQL with pgvector installed
- Ollama with `qwen2.5:0.5b` available for AI-generated replies

## Local setup

1. Create a PostgreSQL database and enable pgvector:

   ```sql
   CREATE DATABASE ticket_crm;
   ```

   Connect to `ticket_crm`, then run:

   ```sql
   CREATE EXTENSION IF NOT EXISTS vector;
   ```

2. Create the classification-anchor table and vector index:

   ```powershell
   psql -d ticket_crm -f src/main/resources/create_tickets_classification_anchors.sql
   ```

3. Configure `src/main/resources/application.yml` with the database URL, username, and password. For example:

   ```yaml
   spring:
     datasource:
       url: jdbc:postgresql://localhost:5432/ticket_crm
       username: postgres
       password: your_local_password
   ```

   The checked-in configuration uses local development defaults; replace them with values for your environment. The application uses Hibernate `ddl-auto: update` for its JPA entities.

4. For AI reply generation, make sure Ollama is running. On systems where Ollama is not already running as a service, start `ollama serve` in its own terminal. Then download the configured model:

   ```powershell
   ollama pull qwen2.5:0.5b
   ```

5. Start the application from the repository root:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

   On macOS or Linux, use `./mvnw spring-boot:run`.

The application listens on `http://localhost:8080`.

## Filesystem knowledge-base ingestion

The application can recursively ingest UTF-8 `.txt` and `.md` files from a local folder into PostgreSQL. Documents are split into overlapping chunks, embedded with the local embedding model, and stored for the selected tenant.

Set these environment variables before starting the application:

```powershell
$env:KNOWLEDGE_BASE_DIRECTORY = 'C:\support\knowledge-base'
$env:KNOWLEDGE_BASE_TENANT_ID = 'uk-retail-test-ltd'
.\mvnw.cmd spring-boot:run
```

`KNOWLEDGE_BASE_DIRECTORY` is optional; when unset, filesystem ingestion is disabled. The tenant defaults to `uk-retail-test-ltd`. Each startup reuses unchanged chunks and updates chunks for modified documents. Removing a document from the folder does not delete its previously ingested chunks from PostgreSQL.

## Dashboard

Open `http://localhost:8080/` and sign in. The current local development credentials are `javainuse` / `javainuse`, configured in `src/main/resources/application.properties`. Change these credentials before using the application outside a local development environment.

Enter a tenant ID in the dashboard and select **Connect**. The demo tenant is:

```text
uk-retail-test-ltd
```

The startup initializer creates three example tickets for this tenant if it does not already have tickets. Other tenant IDs show only their own ticket records.

## Dashboard API

`GET /api/dashboard/tickets` returns ticket summaries for the tenant in the `X-Tenant-ID` request header. The endpoint requires an authenticated session; the dashboard handles the header when loading and refreshing the queue.

Example request after authentication:

```http
GET /api/dashboard/tickets
X-Tenant-ID: uk-retail-test-ltd
Accept: application/json
```

The legacy `/dashboard/tickets` URL redirects to the dashboard. The dashboard also exposes its classification, priority, confidence, search, and ticket-detail views in the browser.

## Build and tests

```powershell
.\mvnw.cmd clean package
.\mvnw.cmd test
```

The Spring application test starts the application context, so PostgreSQL and the required pgvector schema must be available when running tests.

## Project layout

Architecture diagrams and request-flow details are in [`docs/architecture.md`](docs/architecture.md).

```text
src/main/java/com/example/ticketgeneratereply/
  controller/    Dashboard and application controllers
  db/            JPA entities and repositories
  datainit/      Demo ticket, knowledge, and classification-anchor initialization
  service/       Ticket analysis, knowledge retrieval, and reply drafting
  config/        AI model and retry configuration
src/main/resources/
  static/        Support dashboard and ticket UI
  application.yml
  create_tickets_classification_anchors.sql
docs/
  architecture.md
  architecture.puml
```
