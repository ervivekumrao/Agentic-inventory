# ADR 0018: Paginated Response Envelope Standard

## Context
List endpoints such as `GET /api/inventory` and transaction history previously returned unbounded arrays or required pagination metadata. HTTP response headers (such as `X-Total-Count`) are frequently stripped by API gateways, edge proxies, or CORS restrictions, leading to brittle client integration.

## Decision
Adopt a structured, industry-standard JSON Pagination Response Envelope (`PagedResponse<T>`) for all paginated collection endpoints across the microservices.

### Envelope Structure
```json
{
  "content": [ ... ],
  "page": 0,
  "size": 20,
  "totalElements": 150,
  "totalPages": 8,
  "last": false
}
```

## Consequences
- **Type Safety:** Provides explicit, type-safe pagination metadata in the response body.
- **Gateway Friendly:** Prevents metadata loss caused by HTTP header stripping.
- **Client Flexibility:** Allows frontends (`web-ui`) and third-party API consumers to render pagination controls deterministically.
