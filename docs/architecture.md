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
        API[DashboardApiController<br/>GET tickets + saved AI draft / CSRF token]
        Legacy[Legacy dashboard route<br/>redirects to /]
        Repos[Spring Data JPA repositories]
        FileIngest[FileSystemKnowledgeBaseIngestionRunner<br/>ApplicationRunner]
        ChunkStore[KnowledgeBaseChunkStore<br/>transactional JDBC upsert]
        AI[AI ticketing service]
        Analyzer[Local structural analyzer]
        Init[DataInitializer<br/>demo tickets and knowledge]
    end

    subgraph Files[Configured filesystem folder]
        Documents[Recursive UTF-8 .txt and .md documents]
    end

    subgraph Models[Local and external model processes]
        Embed[MiniLM embedding model<br/>local JVM]
        Ollama[Ollama chat model<br/>qwen2.5:0.5b]
    end

    subgraph DB[PostgreSQL with pgvector]
        TicketTables[(Tickets, messages,<br/>customers, users)]
        Knowledge[(Tenant knowledge chunks<br/>source path, chunk index, vectors)]
        Anchors[(Classification<br/>anchors)]
    end

    Agent --> UI
    UI -->|Login and authenticated session| Security
    UI -->|GET /api/dashboard/tickets<br/>X-Tenant-ID| API
    UI -->|GET /api/dashboard/csrf-token| API
    API --> TenantFilter --> Context
    API -->|findByTenantId| Repos
    Repos --> TicketTables
    TicketTables --> Repos
    Repos -->|ticket summary source data| API
    API -->|JSON summaries, latest message and draft| UI
    Legacy --> UI

    Documents -->|startup scan| FileIngest
    FileIngest -->|embed changed chunks| Embed
    FileIngest -->|source chunks and vectors| ChunkStore
    ChunkStore -->|lookup, upsert, stale chunk cleanup| Knowledge

    AI --> Analyzer
    Analyzer --> Embed
    Analyzer -->|nearest anchor| Anchors
    AI -->|tenant-scoped top matches| Knowledge
    AI -->|contextual draft| Ollama
    Init -->|seed demo tickets if empty| Repos
    Init -->|seed demo knowledge| Knowledge
```

The dashboard calculates its visible metrics and distributions in the browser
from the ticket summaries returned by the authenticated API. The tenant header
selects the tenant used for ticket listing; application-level user-to-tenant
membership authorization is not represented by this routing header.

Filesystem ingestion is disabled when `knowledge-base.directory` is empty.
When configured, the application scans that folder recursively at startup for
UTF-8 `.txt` and `.md` files. It chunks text into 1,200-character segments with
150-character overlap, embeds changed chunks locally, and upserts them for
`knowledge-base.tenant-id`. Chunk writes and cleanup of excess chunks for a
modified source file are transactional. Unchanged chunks are not re-embedded;
removing a whole file from disk does not remove its existing database rows.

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
    API-->>UI: Ticket summaries with latest message and saved AI draft
    UI->>UI: Render cards, charts, filters, and ticket details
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
`findByTenantId(tenant)` query. The tenant filter populates `TenantContext` for
requests. Seeders and filesystem ingestion explicitly set `tenant_id`; the
`TenantEntityListener` class exists but is not registered on the JPA entities.

## Filesystem knowledge ingestion flow

```mermaid
sequenceDiagram
    participant App as Spring Boot startup
    participant Runner as FileSystemKnowledgeBaseIngestionRunner
    participant Folder as Configured folder
    participant Store as KnowledgeBaseChunkStore
    participant Embed as MiniLM embedding model
    participant DB as PostgreSQL with pgvector

    App->>Runner: Run ApplicationRunner
    alt Directory is not configured
        Runner->>Runner: Skip filesystem ingestion
    else Directory is configured
        Runner->>Folder: Recursively find .txt and .md files
        loop Each non-empty document
            Runner->>Runner: Read UTF-8 and split into overlapping chunks
            Runner->>Store: Read existing content by tenant, source path, and chunk index
            Store->>DB: SELECT existing chunk text
            DB-->>Store: Existing chunks
            Store-->>Runner: Existing chunk content
            loop Each changed chunk
                Runner->>Embed: Create 384-dimensional embedding
                Embed-->>Runner: Vector
            end
            Runner->>Store: Replace source chunks
            Store->>DB: Transactional JDBC upsert with CAST(... AS vector)
            Store->>DB: Delete excess chunk indexes for this source
        end
    end
```

The configured folder and tenant are controlled by `KNOWLEDGE_BASE_DIRECTORY`
and `KNOWLEDGE_BASE_TENANT_ID` (defaults to `uk-retail-test-ltd`). The ingestion
runner uses JDBC for pgvector reads and writes; it does not load vector columns
as JDBC arrays through JPA.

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
The analyzer reports `1 - cosine_distance` as confidence; this is a similarity
score, not a calibrated probability. With no anchors it currently falls back
to `1.0`. `AITicketingService` sets status to `AI_PROPOSED` at scores of at
least `0.85`, otherwise `OPEN`; dashboard status is read from the ticket record.
