# ADR 0013: Vector Store and Cache Port Interfaces

## Status
Proposed (GATE - Awaiting Approval)

## Context
Currently, vector feedback embedding lookups (`user_feedback_vectors` table with pgvector) and catalog caching (`CatalogCacheService`) are coupled directly to PostgreSQL pgvector SQL functions and Spring Cache abstraction. Wrapping vector stores and remote caches behind explicit port interfaces (`VectorStore` and `CacheStore`) provides isolation, allowing seamless switching between pgvector, Milvus, Qdrant, Redis Vector, or In-Memory test implementations.

## Proposed Design

### VectorStore Port Interface
```java
public interface VectorStore {
    void storeEmbedding(String id, float[] embedding, Map<String, Object> metadata);
    List<VectorSearchResult> searchNearest(float[] queryVector, int topK, double minSimilarity);
}
```

### Implementations
1. `PgVectorStore`: PostgreSQL `pgvector` extension implementation using HNSW cosine index queries (`<=>`).
2. `InMemoryVectorStore`: Java cosine similarity implementation for unit and integration testing without PostgreSQL.

## Migration & Rollback Plan
- **Migration**: Introduce `VectorStore` interface and `PgVectorStore` implementation. Annotate with `@ConditionalOnProperty(name = "app.vector-store.provider", havingValue = "pgvector", matchIfMissing = true)`.
- **Rollback**: Set `app.vector-store.provider=in-memory` to disable external pgvector requirements.
