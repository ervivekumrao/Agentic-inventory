# ADR 0016: HttpOnly Cookie Session & Double-Submit CSRF Architecture

## Status
Accepted & Implemented (HttpOnly `accessToken` + `refreshToken` cookies + `XSRF-TOKEN` / `X-XSRF-TOKEN` double-submit CSRF; `Bearer` retained for service-to-service API callers only)

## Context
Storing JWT bearer tokens in browser `localStorage` exposes credentials to Cross-Site Scripting (XSS) exfiltration. Round 3 (`R3-F` / `T4.2`) completed the migration across both the Spring Boot backend and the React web UI.

## Decision
1. **HttpOnly Cookie Session (`AuthController` + `JwtAuthenticationFilter`):**
   - `POST /api/auth/login` and `POST /api/auth/refresh` issue both `accessToken` (`Path=/`, `HttpOnly`, `SameSite=Lax`, `Secure` in `prod` / HTTPS) and `refreshToken` (`Path=/api/auth`, `HttpOnly`, `SameSite=Lax`, `Secure` in `prod` / HTTPS).
   - `JwtAuthenticationFilter` resolves JWTs from `Authorization: Bearer` (for stateless service-to-service / CLI callers) or the `accessToken` cookie (for browser requests).
   - `POST /api/auth/logout` revokes persisted refresh tokens and clears both cookies (`Max-Age=0`).
2. **React Client (`AuthContext.tsx` & `client.ts`):**
   - Zero `localStorage` token or user storage. User profile/roles/permissions are kept strictly in React state and restored on page load via `GET /api/auth/me` (falling back to `POST /api/auth/refresh`).
   - Axios sends `withCredentials: true` and echoes the `XSRF-TOKEN` cookie in the `X-XSRF-TOKEN` header.
3. **CSRF Enforcement (`SecurityConfig`):**
   - Enabled `CookieCsrfTokenRepository.withHttpOnlyFalse()` with `CsrfTokenRequestAttributeHandler` and eager token materialization (`CsrfCookieFilter` + `GET /api/auth/csrf`).
   - Cookie-authenticated mutating requests without a valid `X-XSRF-TOKEN` header fail with `403 Forbidden`. Stateless `Authorization: Bearer` service-to-service requests and `/api/auth/login` are exempted.
