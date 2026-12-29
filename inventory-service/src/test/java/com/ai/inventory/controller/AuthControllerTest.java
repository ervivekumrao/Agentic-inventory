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
import com.ai.inventory.security.LoginRateLimiterService;
import com.ai.inventory.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthControllerTest {

    private AuthenticationManager authenticationManager;
    private JwtTokenProvider tokenProvider;
    private AuthController authController;

    @BeforeEach
    void setUp() {
        authenticationManager = mock(AuthenticationManager.class);
        tokenProvider = mock(JwtTokenProvider.class);
        authController = new AuthController(authenticationManager, tokenProvider);
    }

    @Test
    void testAuthenticateUserSuccess() {
        AuthRequest request = new AuthRequest("admin", "admin123");
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "admin", "admin123", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );

        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(tokenProvider.generateToken(any())).thenReturn("mocked.jwt.token");
        when(tokenProvider.generateRefreshToken("admin")).thenReturn("mocked.refresh.token");
        when(tokenProvider.getJwtExpirationInMs()).thenReturn(900000L);
        when(tokenProvider.getRefreshTokenExpirationInMs()).thenReturn(604800000L);

        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ResponseEntity<AuthResponse> response = authController.authenticateUser(request, servletRequest, servletResponse);

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getAccessToken()).isEqualTo("mocked.jwt.token");
        assertThat(response.getBody().getUsername()).isEqualTo("admin");
        assertThat(response.getBody().getRoles()).contains("ROLE_ADMIN");

        List<String> setCookies = servletResponse.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(setCookies).anyMatch(c -> c.contains("accessToken=mocked.jwt.token")
                && c.contains("HttpOnly") && c.contains("SameSite=Lax") && c.contains("Path=/"));
        assertThat(setCookies).anyMatch(c -> c.contains("refreshToken=mocked.refresh.token")
                && c.contains("HttpOnly") && c.contains("SameSite=Lax") && c.contains("Path=/api"));
    }

    @Test
    void testLoginSetsSecureCookiesInProdProfileAndLogoutClearsBothCookies() {
        MockEnvironment prodEnv = new MockEnvironment().withProperty("dummy", "1");
        prodEnv.setActiveProfiles("prod");
        AuthController prodController = new AuthController(
                authenticationManager, tokenProvider, new LoginRateLimiterService(), null, null, prodEnv, "auto"
        );

        Authentication auth = new UsernamePasswordAuthenticationToken(
                "manager", "pass", List.of(new SimpleGrantedAuthority("ROLE_MANAGER"))
        );
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(tokenProvider.generateToken(any())).thenReturn("prod.access.jwt");
        when(tokenProvider.generateRefreshToken("manager")).thenReturn("prod.refresh.jwt");
        when(tokenProvider.getJwtExpirationInMs()).thenReturn(900000L);
        when(tokenProvider.getRefreshTokenExpirationInMs()).thenReturn(604800000L);

        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse loginRes = new MockHttpServletResponse();
        prodController.authenticateUser(new AuthRequest("manager", "pass"), req, loginRes);

        List<String> loginCookies = loginRes.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(loginCookies).hasSize(2);
        assertThat(loginCookies).allMatch(c -> c.contains("Secure") && c.contains("HttpOnly") && c.contains("SameSite=Lax"));

        MockHttpServletResponse logoutRes = new MockHttpServletResponse();
        ResponseEntity<Map<String, Object>> logoutBody = prodController.logout(req, logoutRes, auth);
        assertThat(logoutBody.getStatusCode().value()).isEqualTo(200);
        List<String> logoutCookies = logoutRes.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(logoutCookies).anyMatch(c -> c.startsWith("accessToken=;") && c.contains("Max-Age=0") && c.contains("Secure"));
        assertThat(logoutCookies).anyMatch(c -> c.startsWith("refreshToken=;") && c.contains("Max-Age=0") && c.contains("Secure"));
    }

    @Test
    void testRefreshTokenReuseRevokesAllTokensAndLogsAuditEvent() {
        com.ai.inventory.repository.RefreshTokenRepository refreshRepo = mock(com.ai.inventory.repository.RefreshTokenRepository.class);
        com.ai.inventory.service.AuditService auditService = mock(com.ai.inventory.service.AuditService.class);
        AuthController controllerWithAudit = new AuthController(
                authenticationManager, tokenProvider, new LoginRateLimiterService(),
                null, refreshRepo, null, "auto", auditService
        );

        String replayedToken = "replayed.refresh.jwt";
        com.ai.inventory.model.RefreshToken revoked = new com.ai.inventory.model.RefreshToken(
                "alice", "ignored", java.time.Instant.now().plusSeconds(3600)
        );
        revoked.setRevoked(true);

        when(tokenProvider.validateToken(replayedToken)).thenReturn(true);
        when(tokenProvider.getUsernameFromJwt(replayedToken)).thenReturn("alice");
        when(refreshRepo.findByTokenHash(any())).thenReturn(java.util.Optional.of(revoked));

        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        ResponseEntity<?> response = controllerWithAudit.refreshToken(req, res, Map.of("refreshToken", replayedToken));

        assertThat(response.getStatusCode().value()).isEqualTo(401);
        org.mockito.Mockito.verify(refreshRepo).revokeAllByUsername("alice");
        org.mockito.Mockito.verify(auditService).logEvent(
                org.mockito.ArgumentMatchers.eq("alice"),
                org.mockito.ArgumentMatchers.eq("REFRESH_TOKEN_REUSE_DETECTED"),
                org.mockito.ArgumentMatchers.eq("REFRESH_TOKEN"),
                org.mockito.ArgumentMatchers.eq("alice"),
                org.mockito.ArgumentMatchers.anyString()
        );
        List<String> cookies = res.getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(cookies).anyMatch(c -> c.startsWith("refreshToken=;") && c.contains("Max-Age=0"));
    }
}
