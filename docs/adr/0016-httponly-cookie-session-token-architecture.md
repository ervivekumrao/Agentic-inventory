# ADR 0016: HttpOnly Cookie Session vs LocalStorage JWT Architecture

## Status
Proposed (GATE - Awaiting Approval)

> **Current implementation note:** The UI currently uses `localStorage` (`smart_inventory_jwt`) in `AuthContext.tsx` until task T4.2 is implemented.

## Context
Currently, `AuthContext.tsx` stores the JWT bearer token in browser `localStorage` (`localStorage.getItem('smart_inventory_token')`). Tokens stored in `localStorage` are vulnerable to Cross-Site Scripting (XSS) exfiltration if an attacker injects malicious scripts into the frontend DOM context.

## Proposed Changes

### Option 1: `httpOnly` Cookie Sessions (Recommended)
- Modify `/api/auth/login` endpoint to issue JWT access tokens inside a `Set-Cookie: jwtToken=...; HttpOnly; Secure; SameSite=Strict` HTTP response header.
- Remove `localStorage` token read/write logic in `AuthContext.tsx`.
- Browser automatically includes `httpOnly` cookie on same-site API requests (`credentials: 'same-origin'`), rendering tokens inaccessible to client-side JavaScript scripts.

### Option 2: Short-Lived Access Token + Refresh Token
- Issue a short-lived access token (15-minute TTL) kept in memory (`AuthContext` state) combined with a long-lived refresh token stored in an `httpOnly` cookie (`/api/auth/refresh`).

## Migration & Rollback Plan
- **Migration**: Add `/api/auth/refresh` endpoint and `httpOnly` cookie configuration in `SecurityConfig.java`. Update `AuthContext.tsx` to rely on cookie session state.
- **Rollback**: Fall back to Authorization Header bearer token transmission if cross-domain CORS requires multi-domain API deployment.
