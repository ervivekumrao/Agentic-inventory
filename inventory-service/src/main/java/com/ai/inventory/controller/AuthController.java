/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ai.inventory.controller;

import com.ai.inventory.dto.AuthRequest;
import com.ai.inventory.dto.AuthResponse;
import com.ai.inventory.exception.RateLimitExceededException;
import com.ai.inventory.model.RefreshToken;
import com.ai.inventory.model.UserEntity;
import com.ai.inventory.repository.RefreshTokenRepository;
import com.ai.inventory.repository.UserRepository;
import com.ai.inventory.security.LoginRateLimiterService;
import com.ai.inventory.security.jwt.JwtAuthenticationFilter;
import com.ai.inventory.security.jwt.JwtTokenProvider;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Controller providing user authentication, HttpOnly cookie JWT session issuance,
 * CSRF token bootstrap, session refresh, and logout endpoints.
 */
@RestController
@RequestMapping({"/api/v1/auth", "/api/auth"})
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);
    private static final String REFRESH_TOKEN_COOKIE_NAME = "refreshToken";

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final LoginRateLimiterService rateLimiterService;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Environment environment;
    private final String cookieSecureMode;
    private final com.ai.inventory.service.AuditService auditService;

    @Autowired
    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            LoginRateLimiterService rateLimiterService,
            @Autowired(required = false) UserRepository userRepository,
            @Autowired(required = false) RefreshTokenRepository refreshTokenRepository,
            @Autowired(required = false) Environment environment,
            @Value("${app.security.cookie-secure:auto}") String cookieSecureMode,
            @Autowired(required = false) com.ai.inventory.service.AuditService auditService) {
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
        this.rateLimiterService = rateLimiterService;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.environment = environment;
        this.cookieSecureMode = cookieSecureMode != null ? cookieSecureMode : "auto";
        this.auditService = auditService;
    }

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            LoginRateLimiterService rateLimiterService,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            Environment environment,
            String cookieSecureMode) {
        this(authenticationManager, tokenProvider, rateLimiterService, userRepository, refreshTokenRepository, environment, cookieSecureMode, null);
    }

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            LoginRateLimiterService rateLimiterService,
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository) {
        this(authenticationManager, tokenProvider, rateLimiterService, userRepository, refreshTokenRepository, null, "auto");
    }

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            LoginRateLimiterService rateLimiterService) {
        this(authenticationManager, tokenProvider, rateLimiterService, null, null, null, "auto");
    }

    public AuthController(AuthenticationManager authenticationManager, JwtTokenProvider tokenProvider) {
        this(authenticationManager, tokenProvider, new LoginRateLimiterService(), null, null, null, "auto");
    }

    private boolean isCookieSecure(HttpServletRequest request) {
        if ("true".equalsIgnoreCase(cookieSecureMode)) {
            return true;
        }
        if ("false".equalsIgnoreCase(cookieSecureMode)) {
            return false;
        }
        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))) {
            return true;
        }
        return request != null && request.isSecure();
    }

    private void writeSessionCookies(
            HttpServletRequest request,
            HttpServletResponse response,
            String accessToken,
            String refreshTokenStr) {
        if (response == null) {
            return;
        }
        boolean secure = isCookieSecure(request);
        ResponseCookie accessCookie = ResponseCookie.from(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE_NAME, accessToken)
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .maxAge(Math.max(1L, tokenProvider.getJwtExpirationInMs() / 1000))
                .sameSite("Lax")
                .build();
        ResponseCookie refreshCookie = ResponseCookie.from(REFRESH_TOKEN_COOKIE_NAME, refreshTokenStr)
                .httpOnly(true)
                .secure(secure)
                .path("/api")
                .maxAge(Math.max(1L, tokenProvider.getRefreshTokenExpirationInMs() / 1000))
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    private void clearSessionCookies(HttpServletRequest request, HttpServletResponse response) {
        if (response == null) {
            return;
        }
        boolean secure = isCookieSecure(request);
        ResponseCookie accessCookie = ResponseCookie.from(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .maxAge(0)
                .sameSite("Lax")
                .build();
        ResponseCookie refreshCookie = ResponseCookie.from(REFRESH_TOKEN_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secure)
                .path("/api")
                .maxAge(0)
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            return String.valueOf(token.hashCode());
        }
    }

    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> csrf(HttpServletRequest request) {
        if (request == null) {
            return ResponseEntity.ok(Map.of());
        }
        CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
        if (csrfToken == null) {
            return ResponseEntity.ok(Map.of());
        }
        return ResponseEntity.ok(Map.of(
                "token", csrfToken.getToken(),
                "headerName", csrfToken.getHeaderName(),
                "parameterName", csrfToken.getParameterName()
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> authenticateUser(
            @Valid @RequestBody AuthRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response) {

        String clientIp = (request != null && request.getRemoteAddr() != null) ? request.getRemoteAddr() : "127.0.0.1";
        String username = (loginRequest != null && loginRequest.getUsername() != null) ? loginRequest.getUsername().trim().toLowerCase() : "";
        String rateLimitKey = clientIp + ":" + username;
        String usernameKey = "user:" + username;

        if (rateLimiterService.isBlocked(rateLimitKey) || (!username.isEmpty() && rateLimiterService.isBlocked(usernameKey))) {
            throw new RateLimitExceededException("Too many failed login attempts. Account temporarily locked out.");
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(),
                            loginRequest.getPassword()
                    )
            );

            rateLimiterService.resetAttempts(rateLimitKey);
            if (!username.isEmpty()) {
                rateLimiterService.resetAttempts(usernameKey);
            }
            SecurityContextHolder.getContext().setAuthentication(authentication);

            String accessToken = tokenProvider.generateToken(authentication);
            String refreshTokenStr = tokenProvider.generateRefreshToken(authentication.getName());

            if (refreshTokenRepository != null) {
                try {
                    refreshTokenRepository.revokeAllByUsername(authentication.getName());
                    Instant expiresAt = Instant.now().plusMillis(tokenProvider.getRefreshTokenExpirationInMs());
                    refreshTokenRepository.save(new RefreshToken(authentication.getName(), hashToken(refreshTokenStr), expiresAt));
                } catch (Exception e) {
                    log.warn("Failed to persist RefreshToken: {}", e.getMessage());
                }
            }

            writeSessionCookies(request, response, accessToken, refreshTokenStr);

            if (auditService != null) {
                auditService.logEvent(authentication.getName(), "LOGIN_SUCCESS", "AUTH", authentication.getName(), "User signed in");
            }

            List<String> roles = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toList());

            UserEntity user = userRepository != null ? userRepository.findByUsername(authentication.getName()).orElse(null) : null;
            String fullName = user != null ? user.getFullName() : null;
            String email = user != null ? user.getEmail() : null;

            return ResponseEntity.ok(new AuthResponse(
                    accessToken,
                    tokenProvider.getJwtExpirationInMs(),
                    authentication.getName(),
                    fullName,
                    email,
                    roles
            ));
        } catch (org.springframework.security.core.AuthenticationException e) {
            rateLimiterService.recordFailedAttempt(rateLimitKey);
            if (!username.isEmpty()) {
                rateLimiterService.recordFailedAttempt(usernameKey);
            }
            if (auditService != null) {
                auditService.logEvent(username.isEmpty() ? "anonymous" : username, "LOGIN_FAILED", "AUTH", username.isEmpty() ? null : username, "Failed login attempt");
            }
            throw new org.springframework.security.authentication.BadCredentialsException("Invalid username or password");
        }
    }

    public ResponseEntity<AuthResponse> authenticateUser(@Valid @RequestBody AuthRequest loginRequest) {
        return authenticateUser(loginRequest, null, null);
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestBody(required = false) Map<String, String> body) {

        String refreshTokenStr = null;
        if (request != null && request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (REFRESH_TOKEN_COOKIE_NAME.equals(cookie.getName())) {
                    refreshTokenStr = cookie.getValue();
                    break;
                }
            }
        }
        if ((refreshTokenStr == null || refreshTokenStr.isBlank()) && body != null) {
            refreshTokenStr = body.get("refreshToken");
        }

        if (refreshTokenStr == null || refreshTokenStr.isBlank() || !tokenProvider.validateToken(refreshTokenStr)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "UNAUTHORIZED", "message", "Refresh token is missing, invalid, or expired"));
        }

        String username = tokenProvider.getUsernameFromJwt(refreshTokenStr);
        String tokenHash = hashToken(refreshTokenStr);

        if (refreshTokenRepository != null) {
            Optional<RefreshToken> anyStored = refreshTokenRepository.findByTokenHash(tokenHash);
            if (anyStored.isPresent() && anyStored.get().isRevoked()) {
                String compromisedUser = anyStored.get().getUsername();
                log.warn("Refresh token reuse detected for user {}; revoking all tokens", compromisedUser);
                refreshTokenRepository.revokeAllByUsername(compromisedUser);
                if (auditService != null) {
                    auditService.logEvent(
                            compromisedUser,
                            "REFRESH_TOKEN_REUSE_DETECTED",
                            "REFRESH_TOKEN",
                            compromisedUser,
                            "Revoked all refresh tokens after reuse of a rotated or revoked token"
                    );
                }
                clearSessionCookies(request, response);
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "UNAUTHORIZED", "message", "Refresh token reuse detected; all sessions revoked"));
            }
            if (anyStored.isEmpty() || anyStored.get().getExpiresAt().isBefore(Instant.now())) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(Map.of("error", "UNAUTHORIZED", "message", "Refresh token is revoked or expired on server"));
            }
        }

        UserEntity user = userRepository != null ? userRepository.findByUsername(username).orElse(null) : null;
        if (user != null && !user.isEnabled()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "UNAUTHORIZED", "message", "User account is disabled"));
        }

        List<String> roles = user != null
                ? user.getRoles().stream().map(r -> r.getName()).collect(Collectors.toList())
                : List.of("ROLE_USER");

        String newAccessToken = tokenProvider.generateTokenForUsername(username, roles);
        String newRefreshTokenStr = tokenProvider.generateRefreshToken(username);

        if (refreshTokenRepository != null) {
            try {
                refreshTokenRepository.revokeByTokenHash(tokenHash);
                Instant expiresAt = Instant.now().plusMillis(tokenProvider.getRefreshTokenExpirationInMs());
                refreshTokenRepository.save(new RefreshToken(username, hashToken(newRefreshTokenStr), expiresAt));
            } catch (Exception e) {
                log.warn("Failed to rotate RefreshToken: {}", e.getMessage());
            }
        }

        writeSessionCookies(request, response, newAccessToken, newRefreshTokenStr);

        return ResponseEntity.ok(new AuthResponse(
                newAccessToken,
                tokenProvider.getJwtExpirationInMs(),
                username,
                user != null ? user.getFullName() : null,
                user != null ? user.getEmail() : null,
                roles
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) {

        String refreshTokenStr = null;
        if (request != null && request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (REFRESH_TOKEN_COOKIE_NAME.equals(cookie.getName())) {
                    refreshTokenStr = cookie.getValue();
                    break;
                }
            }
        }

        if (refreshTokenStr != null && refreshTokenRepository != null) {
            try {
                refreshTokenRepository.revokeByTokenHash(hashToken(refreshTokenStr));
            } catch (Exception ignored) {}
        }
        if (authentication != null && refreshTokenRepository != null) {
            try {
                refreshTokenRepository.revokeAllByUsername(authentication.getName());
            } catch (Exception ignored) {}
        }

        if (auditService != null && authentication != null && authentication.getName() != null) {
            auditService.logEvent(authentication.getName(), "LOGOUT", "AUTH", authentication.getName(), "User signed out");
        }

        clearSessionCookies(request, response);

        SecurityContextHolder.clearContext();
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthResponse> getCurrentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        UserEntity user = userRepository != null ? userRepository.findByUsername(authentication.getName()).orElse(null) : null;
        String fullName = user != null ? user.getFullName() : null;
        String email = user != null ? user.getEmail() : null;

        return ResponseEntity.ok(new AuthResponse(
                null,
                tokenProvider.getJwtExpirationInMs(),
                authentication.getName(),
                fullName,
                email,
                roles
        ));
    }
}
