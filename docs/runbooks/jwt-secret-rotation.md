# JWT Secret Rotation Runbook

## Security Requirements
- In `prod` profile, `ProdSecurityValidator` refuses startup if `APP_JWT_SECRET` is blank or shorter than 32 bytes (`256 bits`).
- Tokens are signed with HMAC-SHA (`JwtTokenProvider`) and stored in `HttpOnly; SameSite=Lax` (`Secure` in `prod`/HTTPS) cookies (`accessToken`, `refreshToken`) with double-submit CSRF protection (`X-XSRF-TOKEN`).

## Zero-Downtime Rotation Procedure
1. **Generate a strong new secret (minimum 48+ random bytes):**
   ```bash
   openssl rand -base64 48
   ```
2. **Pre-rotation preparation:**
   - Schedule rotation during a low-traffic window, or deploy a dual-verification key (`APP_JWT_PREVIOUS_SECRET`) if zero session invalidation is required for active access tokens.
   - Notify operators if single-key rotation is used (active browser sessions will seamlessly re-authenticate or refresh if refresh token rotation is invalidating old JWTs).
3. **Update Kubernetes Secret / Helm release:**
   ```bash
   kubectl create secret generic smart-inventory-secrets \
     --from-literal=APP_JWT_SECRET="<NEW_SECRET>" \
     --dry-run=client -o yaml | kubectl apply -n inventory -f -
   kubectl rollout restart deployment/inventory-service -n inventory
   ```
4. **Verify rollout:**
   - Confirm `/actuator/health/readiness` is `UP` on all new pods.
   - Verify old unsigned/stale-key tokens are rejected with `401 Unauthorized` and new logins succeed via `POST /api/auth/login`.
5. **Cleanup:** Purge previous secret material from secret manager history once retention policy permits and log the rotation timestamp in change management.
