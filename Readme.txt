## What the project does

This is a Java 25 / Spring Boot application for an AI-assisted customer support ticket workflow. It classifies incoming messages, searches a tenant’s policy documents for relevant context, and drafts a reply for an agent to review.

The AI stack uses LangChain4j with a local Ollama chat model (qwen2.5:0.5b) and a local MiniLM embedding model. PostgreSQL stores tickets and knowledge documents; vector similarity search uses pgvector.

## Main parts

- Ticket workflow: AITicketingService classifies messages using stored classification anchors, retrieves up to three relevant knowledge chunks, and drafts a response. It falls back to a standard reply if context is missing or generation fails.
- Agent dashboard: TicketDashboardController serves ticket views and lets an agent edit and approve a proposed draft. The approval handler updates the ticket; actual email delivery is currently a placeholder.
- Data model: JPA entities represent tenants, customers, users, tickets, messages, and knowledge embeddings.
- Tenant handling: tenant context, request filtering, and entity hooks support separating data by tenant.
- Demo endpoints: SmokeTestController includes a pipeline diagnostic and an endpoint for seeding sample knowledge.
- UI and docs: static ticket pages live under src/main/resources/static; architecture diagrams are in docs.

## Running configuration and caveats

The app is configured for port 8080, PostgreSQL on localhost:5432, and Ollama on localhost:11434.
The checked-in properties include demo login credentials (javainuse / javainuse).