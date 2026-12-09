package com.example.ticketgeneratereply.db;



import jakarta.persistence.*;
import org.hibernate.annotations.Filter;

@Entity
@Table(name = "knowledge_embeddings", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"tenant_id", "source_path", "chunk_index"})
})
@Filter(name = "tenantFilter")
public class KnowledgeEmbedding extends BaseTenantEntity{

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private java.util.UUID id;

    @Column(nullable = false)
    private String referenceTitle; // e.g., "Refund Policy v2"

    @Column(columnDefinition = "TEXT", nullable = false)
    private String rawContentChunk; // The parsed text snippet fed to LLM context

    /** Stores the local MiniLM embedding as a 384-dimensional pgvector value. */
    @Column(columnDefinition = "vector(384)", nullable = false)
    private float[] embedding;

    @Column(name = "source_path")
    private String sourcePath;

    @Column(name = "chunk_index")
    private Integer chunkIndex;

    // Getters and Setters
    public java.util.UUID getId() { return id; }
    public String getReferenceTitle() { return referenceTitle; }
    public void setReferenceTitle(String referenceTitle) { this.referenceTitle = referenceTitle; }
    public String getRawContentChunk() { return rawContentChunk; }
    public void setRawContentChunk(String rawContentChunk) { this.rawContentChunk = rawContentChunk; }
    public float[] getEmbedding() { return embedding; }
    public void setEmbedding(float[] embedding) { this.embedding = embedding; }
    public String getSourcePath() { return sourcePath; }
    public void setSourcePath(String sourcePath) { this.sourcePath = sourcePath; }
    public Integer getChunkIndex() { return chunkIndex; }
    public void setChunkIndex(Integer chunkIndex) { this.chunkIndex = chunkIndex; }
}

