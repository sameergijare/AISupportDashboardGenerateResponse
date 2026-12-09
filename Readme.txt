AI CUSTOMER SUPPORT TICKET DASHBOARD
====================================

This multi-tenant Spring Boot application supports customer-support ticket
classification and AI-assisted reply drafting. Its browser dashboard shows
ticket and classification metrics, priority distribution, and ticket details.

FEATURES
--------
- Support overview with total, active, high/urgent, and AI-classified ticket
  counts.
- Classification view with category breakdowns and confidence groups to help
  agents identify classifications that may need review.
- Searchable, filterable ticket queue (status, classification, and priority).
- Ticket detail panel with customer information, latest message, AI draft,
  classification, assignment, and creation date.
- Tenant-aware dashboard API using the X-Tenant-ID request header.
- Protected dashboard access with sign-in and CSRF-protected sign-out.
- Local AI stack using Ollama for chat and a bundled MiniLM embedding model.
- Startup demo tickets for tenant uk-retail-test-ltd when that tenant has no
  existing tickets.

TECHNOLOGY AND REQUIREMENTS
---------------------------
- Java 25
- Spring Boot 4.1.1, Spring MVC, Spring Security, Spring Data JPA
- PostgreSQL with pgvector installed
- Ollama and qwen2.5:0.5b for AI-generated replies
- Maven Wrapper

LOCAL SETUP
-----------
1. Create a PostgreSQL database named ticket_crm.
2. Connect to the database and enable pgvector:

       CREATE EXTENSION IF NOT EXISTS vector;

3. Create the classification-anchor table and vector index from the repository
   root:

       psql -d ticket_crm -f src/main/resources/create_tickets_classification_anchors.sql

4. Edit src/main/resources/application.yml to configure the PostgreSQL URL,
   username, and password. Example URL:

       jdbc:postgresql://localhost:5432/ticket_crm

   The checked-in configuration contains local-development defaults. Change
   them to match your environment. Hibernate creates or updates the JPA entity
   tables with ddl-auto: update.

5. For AI-generated replies, make sure Ollama is running. If it is not already
   running as a service, start "ollama serve" in its own terminal. Then
   download the model:

       ollama pull qwen2.5:0.5b

6. Start the application from the repository root:

   Windows:
       .\mvnw.cmd spring-boot:run

   macOS/Linux:
       ./mvnw spring-boot:run

The application listens at http://localhost:8080.

OPEN THE DASHBOARD
------------------
Open http://localhost:8080/ and sign in. The current local-development
credentials are:

    Username: javainuse
    Password: javainuse

These are configured in src/main/resources/application.properties. Change
them before exposing the application beyond local development.

Enter a tenant ID and select Connect. The seeded example tenant is:

    uk-retail-test-ltd

The startup initializer creates three sample tickets for this tenant only when
it has no tickets. Other tenant IDs display their own ticket records.

DASHBOARD API
-------------
    GET /api/dashboard/tickets

Requires an authenticated session and the tenant routing header:

    X-Tenant-ID: uk-retail-test-ltd

The browser dashboard adds this header when loading or refreshing data. The
legacy /dashboard/tickets URL redirects to the dashboard.

BUILD AND TEST
--------------
    .\mvnw.cmd clean package
    .\mvnw.cmd test

The Spring application test starts the application context. PostgreSQL and
the pgvector setup must be available to run it.

PROJECT LAYOUT
--------------
src/main/java/com/example/ticketgeneratereply/
    controller/    Dashboard and application controllers
    db/            JPA entities and repositories
    datainit/      Demo tickets, knowledge, and classification anchors
    service/       Ticket analysis, knowledge retrieval, reply drafting
    config/        AI model and retry configuration
src/main/resources/
    static/        Support dashboard and ticket UI
    application.yml
    create_tickets_classification_anchors.sql
