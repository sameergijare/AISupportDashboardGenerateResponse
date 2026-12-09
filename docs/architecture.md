# Architecture diagrams

The diagrams below describe the current dashboard and AI ticket workflow. The
PlantUML component diagram is available in [`architecture.puml`](architecture.puml).
The older PNG export is retained as [`legacy-architecture.png`](legacy-architecture.png);
use the diagrams on this page as the current reference.

## Application components

```mermaid
flowchart LR
    Agent[Support agent]
    subgraph Browser
        UI[Static support dashboard<br/>Overview · Classification · Tickets]
    end

    subgraph App[Spring Boot application :8080]
        Security[Spring Security<br/>Login session and CSRF]
        TenantFilter[TenantFilter<br/>X-Tenant-ID]
        Context[TenantContext<br/>request ThreadLocal]
        API[DashboardApiController<br/>GET tickets / CSRF token]
        Legacy[Legacy dashboard route<br/>redirects to /]
        Repos[Spring Data JPA repositories]
        Listener[TenantEntityListener<br/>tenant on insert]
        AI[AI ticketing service]
        Analyzer[Local structural analyzer]
        Init[DataInitializer<br/>demo tickets and knowledge]
    end

    subgraph Models[Local and external model processes]
        Embed[MiniLM embedding model<br/>local JVM]
        Ollama[Ollama chat model<br/>qwen2.5:0.5b]
    end

    subgraph DB[PostgreSQL with pgvector]
        TicketTables[(Tickets, messages,<br/>customers, users)]
        Knowledge[(Tenant knowledge<br/>embeddings)]
        Anchors[(Classification<br/>anchors)]
    end

    Agent --> UI
    UI -->|Login and authenticated session| Security
    UI -->|GET /api/dashboard/tickets<br/>X-Tenant-ID| API
    UI -->|GET /api/dashboard/csrf-token| API
    API --> TenantFilter --> Context
    API -->|findByTenantId| Repos
    Repos --> TicketTables
    Repos -. writes .-> Listener
    Listener --> Context
    TicketTables --> Repos
    Repos -->|ticket summary source data| API
    API -->|JSON summaries| UI
    Legacy --> UI

    AI --> Analyzer
    Analyzer --> Embed
    Analyzer -->|nearest anchor| Anchors
    AI -->|tenant-scoped top matches| Knowledge
    AI -->|contextual draft| Ollama
    Init -->|seed if empty| Repos
    Init --> Knowledge
```

The dashboard calculates its visible metrics and distributions in the browser
from the ticket summaries returned by the authenticated API. The tenant header
selects the tenant used for ticket listing; application-level user-to-tenant
membership authorization is not represented by this routing header.

## Dashboard request and tenant flow

```mermaid
sequenceDiagram
    actor Agent as Support agent
    participant UI as Browser dashboard
    participant Auth as Spring Security
    participant Filter as TenantFilter
    participant API as DashboardApiController
    participant Repo as TicketRepository
    participant DB as PostgreSQL

    Agent->>UI: Open dashboard and sign in
    UI->>Auth: Request protected dashboard
    Auth-->>UI: Authenticated session and dashboard
    Agent->>UI: Enter tenant ID and connect
    UI->>API: GET /api/dashboard/tickets<br/>X-Tenant-ID: tenant
    Note over UI,API: Browser sends the authenticated session cookie
    Filter->>Filter: Read X-Tenant-ID
    Filter->>Filter: Set TenantContext for request
    API->>Repo: findByTenantId(tenant)
    Repo->>DB: Select tickets for tenant
    DB-->>Repo: Tickets and related data
    Repo-->>API: Tenant-scoped records
    API-->>UI: Ticket summary JSON
    UI->>UI: Render cards, charts, filters, and details
    Filter->>Filter: Clear TenantContext

    opt Agent signs out
        UI->>API: GET /api/dashboard/csrf-token
        API-->>UI: CSRF token
        UI->>Auth: POST /logout with CSRF token
        Auth-->>UI: Redirect to sign-in
    end
```

`GET /api/dashboard/tickets` is protected by the authenticated session and
expects `X-Tenant-ID`. The dashboard API performs an explicit
`findByTenantId(tenant)` query. `TenantEntityListener` supplies the current
tenant when tenant entities are inserted.

## Ticket classification and reply-drafting flow

```mermaid
sequenceDiagram
    participant Demo as SmokeTestController diagnostic
    participant Service as AITicketingService
    participant Analyzer as LocalStructuralAnalyzer
    participant Embed as MiniLM embedding model
    participant Anchors as PostgreSQL classification anchors
    participant Knowledge as Tenant knowledge embeddings
    participant Ollama as Ollama qwen2.5:0.5b

    Demo->>Service: Process diagnostic sample message
    Service->>Analyzer: Analyze message for category and priority
    Analyzer->>Embed: Embed message
    Embed-->>Analyzer: Message vector
    Analyzer->>Anchors: Find nearest classification anchor
    Anchors-->>Analyzer: Category, inferred priority, similarity
    Analyzer-->>Service: Classification and confidence
    Service->>Embed: Embed message for knowledge retrieval
    Embed-->>Service: Query vector
    Service->>Knowledge: Find top 3 matches for current tenant
    Knowledge-->>Service: Policy/context chunks
    alt Context was found
        Service->>Ollama: Draft response using message and context
        Ollama-->>Service: Proposed response
    else Context is empty or generation fails
        Service->>Service: Use standard fallback response
    end
    Service-->>Demo: Diagnostic classification and draft result
```

The `/public/smoketest` endpoint demonstrates the analysis flow with an
in-memory sample ticket; it is not the application's production ticket
ingestion API. Classification-anchor similarity currently queries the anchor
table without a tenant predicate, while knowledge retrieval filters by tenant.
