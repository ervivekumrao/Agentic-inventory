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

package com.smartinventory.inventory.controller;

import com.smartinventory.inventory.dto.AuthRequest;
import com.smartinventory.inventory.dto.AuthResponse;
import com.smartinventory.inventory.exception.RateLimitExceededException;
import com.smartinventory.inventory.model.UserEntity;
import com.smartinventory.inventory.repository.UserRepository;
import com.smartinventory.inventory.security.LoginRateLimiterService;
import com.smartinventory.inventory.security.jwt.JwtTokenProvider;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Controller providing user authentication and JWT token issuance endpoints.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider tokenProvider;
    private final LoginRateLimiterService rateLimiterService;
    private final UserRepository userRepository;

    @Autowired
    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            LoginRateLimiterService rateLimiterService,
            @Autowired(required = false) UserRepository userRepository) {
        this.authenticationManager = authenticationManager;
        this.tokenProvider = tokenProvider;
        this.rateLimiterService = rateLimiterService;
        this.userRepository = userRepository;
    }

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtTokenProvider tokenProvider,
            LoginRateLimiterService rateLimiterService) {
        this(authenticationManager, tokenProvider, rateLimiterService, null);
    }

    public AuthController(AuthenticationManager authenticationManager, JwtTokenProvider tokenProvider) {
        this(authenticationManager, tokenProvider, new LoginRateLimiterService(), null);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> authenticateUser(
            @Valid @RequestBody AuthRequest loginRequest,
            HttpServletRequest request) {

        String clientIp = (request != null && request.getRemoteAddr() != null) ? request.getRemoteAddr() : "127.0.0.1";
        String username = (loginRequest != null && loginRequest.getUsername() != null) ? loginRequest.getUsername().trim().toLowerCase() : "";
        String rateLimitKey = clientIp + ":" + username;

        if (rateLimiterService.isBlocked(rateLimitKey)) {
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

            SecurityContextHolder.getContext().setAuthentication(authentication);
            String jwt = tokenProvider.generateToken(authentication);

            List<String> roles = authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .collect(Collectors.toList());

            UserEntity user = userRepository != null ? userRepository.findByUsername(authentication.getName()).orElse(null) : null;
            String fullName = user != null ? user.getFullName() : null;
            String email = user != null ? user.getEmail() : null;

            return ResponseEntity.ok(new AuthResponse(
                    jwt,
                    tokenProvider.getJwtExpirationInMs(),
                    authentication.getName(),
                    fullName,
                    email,
                    roles
            ));
        } catch (org.springframework.security.core.AuthenticationException e) {
            rateLimiterService.recordFailedAttempt(rateLimitKey);
            throw e;
        }
    }

    public ResponseEntity<AuthResponse> authenticateUser(@Valid @RequestBody AuthRequest loginRequest) {
        return authenticateUser(loginRequest, null);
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
