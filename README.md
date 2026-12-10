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

The application can recursively ingest UTF-8 `.txt` and `.md` files from separate local folders into PostgreSQL, one folder per tenant. Documents are split into overlapping chunks, embedded with the local embedding model, and stored with the matching tenant ID in the shared `knowledge_embeddings` table.

Configure the tenant-to-folder mapping in `src/main/resources/application.yml` (or an external Spring configuration file):

```yaml
knowledge-base:
  tenants:
    uk-retail-test-ltd: C:/support/knowledge-base/retail
    acme-saas: C:/support/knowledge-base/acme
```

On startup, each configured folder is scanned recursively and ingested under its corresponding tenant ID. Unchanged chunks are reused, and modified files replace their previous chunks. Removing a document from disk does not delete its previously ingested chunks. Filesystem ingestion is disabled when no tenant mappings are configured. For backward compatibility, a single tenant can still use `KNOWLEDGE_BASE_DIRECTORY` and `KNOWLEDGE_BASE_TENANT_ID`; do not configure those legacy settings alongside `knowledge-base.tenants`.

## Dashboard

Open `http://localhost:8080/` and sign in. For a fresh database, the first administrator is bootstrapped from environment variables. Local defaults are `javainuse` / `local-demo-password-change-me`; set unique values before running the application outside a local demo.

```powershell
$env:APP_BOOTSTRAP_USERNAME = 'admin'
$env:APP_BOOTSTRAP_PASSWORD = 'use-a-unique-password-of-at-least-12-characters'
$env:APP_BOOTSTRAP_TENANT_ID = 'uk-retail-test-ltd'
.\mvnw.cmd spring-boot:run
```

When the database has no accounts, startup creates the bootstrap administrator and binds it to the configured tenant. Once an account exists, bootstrap values are ignored; credentials and tenant assignments are stored in PostgreSQL tables `local_accounts` and `account_tenant_access`. Passwords are stored as password-encoder hashes. Hibernate creates or updates these tables with the other JPA entities.

The dashboard offers only tenants assigned to the authenticated account. The **Accounts** navigation item is available to the bootstrap `ADMIN` and `TENANT_ADMIN` accounts. The bootstrap admin can create tenant administrators, each scoped to exactly one tenant, or support accounts. A tenant administrator can create only `SUPPORT` accounts for their own tenant; the server enforces this scope regardless of submitted tenant IDs. The shared UI uses `GET /api/account-management` to show the caller's permitted account list and `POST /api/account-management/accounts` to create accounts. Account credentials and assignments are stored in PostgreSQL, and passwords must be at least 12 characters. The account-management endpoints require an authenticated `ADMIN` or `TENANT_ADMIN` account and a valid CSRF token for account creation. The separate `/api/admin/accounts` endpoints remain `ADMIN`-only.

Example create request body:

```json
{
  "username": "retail-agent",
  "password": "use-a-unique-strong-password",
  "tenantIds": ["uk-retail-test-ltd"]
}
```

To replace tenant access, send the complete desired list; tenants omitted from the list are revoked:

```json
{
  "tenantIds": ["uk-retail-test-ltd", "another-authorized-tenant"]
}
```

The startup initializer creates three example tickets for `uk-retail-test-ltd` if that tenant has no tickets. Changing a tenant ID in the browser or request header does not grant access.

## Dashboard API

`GET /api/dashboard/tenants` returns the authenticated account's authorized tenant IDs. `GET /api/dashboard/tickets` returns ticket summaries for an authorized tenant in the `X-Tenant-ID` request header. Both endpoints require an authenticated session.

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
