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

package com.ai.inventory.config;

import com.ai.inventory.security.jwt.JwtAuthenticationEntryPoint;
import com.ai.inventory.security.jwt.JwtAuthenticationFilter;
import com.ai.inventory.security.jwt.JwtTokenProvider;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Value("${management.prometheus.scrape-token:${METRICS_SCRAPE_TOKEN:}}")
    private String prometheusScrapeToken = "";

    @Autowired
    public SecurityConfig(
            @Autowired(required = false) JwtTokenProvider tokenProvider,
            @Autowired(required = false) UserDetailsService userDetailsService,
            @Autowired(required = false) JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint) {
        if (tokenProvider != null && userDetailsService != null) {
            this.jwtAuthenticationFilter = new JwtAuthenticationFilter(tokenProvider, userDetailsService);
        } else {
            this.jwtAuthenticationFilter = null;
        }
        this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookiePath("/");

        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName("_csrf");

        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository)
                .csrfTokenRequestHandler(csrfRequestHandler)
                // Stateless Bearer service-to-service calls, public credential login, and HMAC-signed webhooks are exempt;
                // cookie-authenticated sessions (including /api/v1/auth/refresh and /logout) enforce double-submit CSRF.
                .ignoringRequestMatchers(this::isBearerServiceRequest)
                .ignoringRequestMatchers("/api/v1/auth/login", "/api/auth/login", "/api/v1/webhooks/**")
            )
            .headers(headers -> headers
                .frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin)
                .contentTypeOptions(Customizer.withDefaults())
                .httpStrictTransportSecurity(hsts -> hsts
                    .includeSubDomains(true)
                    .maxAgeInSeconds(31536000)
                )
                .referrerPolicy(referrer -> referrer
                    .policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)
                )
                .permissionsPolicyHeader(permissions -> permissions
                    .policy("camera=(), microphone=(), geolocation=(), payment=()")
                )
                .crossOriginOpenerPolicy(coop -> coop
                    .policy(org.springframework.security.web.header.writers.CrossOriginOpenerPolicyHeaderWriter.CrossOriginOpenerPolicy.SAME_ORIGIN)
                )
                .crossOriginResourcePolicy(corp -> corp
                    .policy(org.springframework.security.web.header.writers.CrossOriginResourcePolicyHeaderWriter.CrossOriginResourcePolicy.SAME_ORIGIN)
                )
                .contentSecurityPolicy(csp -> csp
                    .policyDirectives("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self' data:; connect-src 'self' http://localhost:* http://127.0.0.1:*; frame-src 'self' http://localhost:* http://127.0.0.1:*; frame-ancestors 'self' http://localhost:* http://127.0.0.1:*; base-uri 'self'; form-action 'self'")
                )
            )
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/v1/auth/**", "/api/auth/**", "/api/v1/webhooks/**").permitAll()
                .requestMatchers("/api/v1/public/branding", "/branding/**", "/manifest.webmanifest").permitAll()
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers("/actuator/prometheus").access(prometheusAuthorizationManager())
                .requestMatchers("/actuator/**", "/logging-admin.html").hasRole("ADMIN")
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/chat.html", "/index.html", "/", "/*.html", "/static/**", "/assets/**", "/vendor/**", "/favicon.ico", "/vite.svg", "/*.js", "/*.css").permitAll()
                .requestMatchers("/api/v1/ai/**", "/api/ai/**").hasAnyRole("ADMIN", "MANAGER", "ENTRY_OPERATOR", "USER")
                .requestMatchers("/api/v1/admin/**", "/api/admin/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/inventory/**", "/api/inventory/**").hasAnyRole("ADMIN", "MANAGER", "ENTRY_OPERATOR", "USER")
                .requestMatchers(HttpMethod.POST, "/api/v1/inventory/reservations/**", "/api/inventory/reservations/**").hasAnyRole("ADMIN", "MANAGER", "ENTRY_OPERATOR", "USER")
                .requestMatchers(HttpMethod.POST, "/api/v1/inventory/locations/**", "/api/inventory/locations/**").hasAnyRole("ADMIN", "MANAGER")
                .requestMatchers(HttpMethod.POST, "/api/v1/inventory/**", "/api/inventory/**").hasAnyRole("ADMIN", "MANAGER", "ENTRY_OPERATOR")
                .requestMatchers(HttpMethod.PUT, "/api/v1/inventory/**", "/api/inventory/**").hasAnyRole("ADMIN", "MANAGER", "ENTRY_OPERATOR")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/inventory/**", "/api/inventory/**").hasRole("ADMIN")
                .anyRequest().authenticated()
            )
            .httpBasic(AbstractHttpConfigurer::disable)
            .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class);

        http.exceptionHandling(eh -> {
            if (jwtAuthenticationEntryPoint != null) {
                eh.authenticationEntryPoint(jwtAuthenticationEntryPoint);
            }
            eh.accessDeniedHandler((request, response, accessDeniedException) -> {
                response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN);
                response.setContentType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"error\":\"FORBIDDEN\",\"message\":\"Access Denied: You do not have permission to perform this action.\"}");
            });
        });
        if (jwtAuthenticationFilter != null) {
            http.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }

    private AuthorizationManager<RequestAuthorizationContext> prometheusAuthorizationManager() {
        AuthorizationManager<RequestAuthorizationContext> scrapeTokenAuth =
                (authentication, context) -> new AuthorizationDecision(hasValidScrapeToken(context.getRequest()));
        return AuthorizationManagers.anyOf(scrapeTokenAuth, AuthorityAuthorizationManager.hasRole("ADMIN"));
    }

    private boolean hasValidScrapeToken(HttpServletRequest request) {
        if (!StringUtils.hasText(prometheusScrapeToken)) {
            return false;
        }
        String candidate = extractScrapeToken(request);
        if (!StringUtils.hasText(candidate)) {
            return false;
        }
        return MessageDigest.isEqual(
                prometheusScrapeToken.trim().getBytes(StandardCharsets.UTF_8),
                candidate.trim().getBytes(StandardCharsets.UTF_8));
    }

    private static String extractScrapeToken(HttpServletRequest request) {
        String headerToken = request.getHeader("X-Metrics-Token");
        if (StringUtils.hasText(headerToken)) {
            return headerToken;
        }
        String authHeader = request.getHeader("Authorization");
        if (StringUtils.hasText(authHeader) && authHeader.startsWith("Bearer ")) {
            return authHeader.substring(7);
        }
        return null;
    }

    private boolean isBearerServiceRequest(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        return StringUtils.hasText(authHeader) && authHeader.startsWith("Bearer ");
    }

    private static final class CsrfCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(
                @org.springframework.lang.NonNull HttpServletRequest request,
                @org.springframework.lang.NonNull HttpServletResponse response,
                @org.springframework.lang.NonNull FilterChain filterChain)
                throws ServletException, IOException {
            CsrfToken csrfToken = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            if (csrfToken != null) {
                csrfToken.getToken();
            }
            filterChain.doFilter(request, response);
        }
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @org.springframework.beans.factory.annotation.Value("${ALLOWED_ORIGINS:${app.cors.allowed-origins:}}") String configuredOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        String allowedOrigins = (configuredOrigins != null && !configuredOrigins.isBlank())
                ? configuredOrigins
                : System.getenv("ALLOWED_ORIGINS");
        if (allowedOrigins != null && !allowedOrigins.isBlank()) {
            configuration.setAllowedOriginPatterns(List.of(allowedOrigins.split(",")));
        } else {
            configuration.setAllowedOriginPatterns(List.of("http://localhost:[*]", "http://127.0.0.1:[*]"));
        }
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
