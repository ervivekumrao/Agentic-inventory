# ADR 0023: Session Refresh Token Architecture and Automatic 401/403 Session Cleanup

## Status
Accepted

## Context
Previously, the application issued a single long-lived JWT access token stored in browser `localStorage`. When the backend server restarted with a new secret key, or when a token expired or became invalid:
1. Spring Security returned `403 Forbidden` for unauthenticated requests on role-protected `/api/**` routes.
2. The frontend Axios interceptors only checked for `401 Unauthorized` errors to purge session state and call `logout()`.
3. When `403` occurred, `localStorage` retained the invalid token, leaving signed-in browsers stuck on the Dashboard displaying a red error banner (`Request failed with status code 403`) until the user manually signed out.

## Decision

1. **Short-Lived Access Token + Long-Lived Refresh Token**:
   - Access tokens have a 15-minute TTL used in `Authorization: Bearer <token>` HTTP headers.
   - Long-lived refresh tokens (7-day TTL) are stored in an `HttpOnly; SameSite=Strict` cookie (`/api/auth/refresh`) and backed by a `RefreshToken` repository (`user_refresh_tokens`).

2. **Silent Background Renewal (`POST /api/auth/refresh`)**:
   - When an access token expires during active user session, the frontend automatically issues `POST /api/auth/refresh` to transparently acquire a new 15-minute access token without prompting the user for password.

3. **Standardized HTTP 401 Unauthorized EntryPoint**:
   - `JwtAuthenticationEntryPoint` intercepts unauthenticated or invalid token requests to `/api/**` and returns `HTTP 401 Unauthorized` with `WWW-Authenticate: Bearer error="invalid_token"`.

4. **Frontend 401 & 403 Session Cleanup Interceptor**:
   - `web-ui/src/api/client.ts` and `web-ui/src/context/AuthContext.tsx` intercept both `401` AND `403` responses.
   - If silent refresh fails (server restarted with rotated secret or session revoked), the frontend immediately clears `localStorage`, resets `AuthContext` state (`isAuthenticated: false`), and automatically transitions the user to `<LoginScreen />`.

5. **JWT Secret Persistence**:
   - Local environment setup script (`scripts/setup.sh`) preserves `APP_JWT_SECRET` in `.env` across local restarts.

## Consequences
### Positive
- **Automatic Recovery**: Invalid, expired, or server-reset sessions automatically redirect to the login screen without showing broken error banners.
- **Enhanced Security**: Access tokens are short-lived (15 mins), and refresh tokens are stored in `HttpOnly` cookies immune to XSS exfiltration.
- **Seamless User Experience**: Active users remain logged in via background silent refresh.

### Negative
- **Database Storage**: The server maintains active `user_refresh_tokens` rows for validation and revocation.
