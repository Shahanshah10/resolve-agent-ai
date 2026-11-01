package com.shah.codeagent.security;

import com.shah.codeagent.security.audit.SecurityAuditFilter;
import com.shah.codeagent.security.CorrelationIdFilter;
import com.shah.codeagent.security.ratelimit.RateLimitFilter;
import jakarta.servlet.Filter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import com.shah.codeagent.security.audit.SecurityAuditRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityAuditFilter securityAuditFilter(SecurityAuditRepository repository) {
        return new SecurityAuditFilter(repository);
    }

    @Bean
    CorrelationIdFilter correlationIdFilter() {
        return new CorrelationIdFilter();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        // Replace with your actual frontend origin
        configuration.setAllowedOrigins(List.of("http://localhost:3000", "http://localhost:5173"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With",
                "Idempotency-Key", "X-Correlation-ID"));
        configuration.setExposedHeaders(List.of("X-Correlation-ID", "X-Request-Id"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityAuditFilter auditFilter,
                                            CorrelationIdFilter correlationIdFilter, RateLimitFilter rateLimitFilter) {
        return http
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(RequestCacheConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/api/v1/webhooks/github").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/activity").hasAnyRole("DEVELOPER", "REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/approvals/**").hasAnyRole("REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v1/approvals/**").hasAnyRole("REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/issues", "/api/v1/issues/merged",
                                "/api/v1/issues/*/review-history", "/api/v1/issues/pull-requests")
                        .hasAnyRole("DEVELOPER", "REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/patch-proposals", "/api/v1/patch-proposals/*/diff")
                        .hasAnyRole("DEVELOPER", "REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/issues/reviews").hasAnyRole("REVIEWER", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/issues/pull-requests/*/release")
                        .hasAnyRole("REVIEWER", "ADMIN")
                        .requestMatchers("/api/v1/patch-proposals/*/validate-and-publish").hasAnyRole("DEVELOPER", "ADMIN")
                        .requestMatchers("/api/v1/patch-validation-jobs/**").hasAnyRole("DEVELOPER", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/repositories/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/repositories/**", "/api/v1/scans/**", "/api/v1/issues/**",
                                "/api/v1/discovery-reports/**", "/api/v1/patch-proposals/**")
                        .hasAnyRole("DEVELOPER", "ADMIN")
                        .anyRequest().authenticated())
                .httpBasic(basic -> basic.authenticationEntryPoint(new ApiBasicAuthenticationEntryPoint()))
                // This service exposes a stateless JSON API, not browser sessions. Replace HTTP Basic
                // with an organization identity provider before internet-facing deployment.
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                        .contentTypeOptions(Customizer.withDefaults())
                        .referrerPolicy(referrer -> referrer.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .addFilterBefore(auditFilter, BasicAuthenticationFilter.class)
                .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(correlationIdFilter, org.springframework.security.web.context.SecurityContextHolderFilter.class)
                .build();
    }

    @Bean
    FilterRegistrationBean<Filter> disableServletRegistration(SecurityAuditFilter filter) {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false); // the audit filter is installed only inside Spring Security
        return registration;
    }

    @Bean
    FilterRegistrationBean<Filter> disableCorrelationIdServletRegistration(CorrelationIdFilter filter) {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Local-development bootstrap only. Replace with an organization identity provider in production.
     */
    @Bean
    UserDetailsService userDetailsService(
            PasswordEncoder passwordEncoder,
            @Value("${code-agent.security.username}") String username,
            @Value("${code-agent.security.password}") String password,
            @Value("${code-agent.security.roles:DEVELOPER,REVIEWER,ADMIN}") String configuredRoles) {

        if (password == null || password.isBlank()
                || password.equals("change-me-before-use")
                || password.toLowerCase(java.util.Locale.ROOT).startsWith("replace_")
                || password.contains("not-for-production")) {
            throw new IllegalStateException(
                    "Set CODE_AGENT_SECURITY_PASSWORD to a non-default secret before starting the app.");
        }
        String[] roles = java.util.Arrays.stream(configuredRoles.split(","))
                .map(String::trim).filter(s -> !s.isBlank())
                .map(s -> s.replaceFirst("(?i)^ROLE_", ""))
                .peek(role -> {
                    if (!role.matches("[A-Z][A-Z0-9_]{0,49}"))
                        throw new IllegalStateException("Invalid configured security role.");
                }).toArray(String[]::new);
        if (roles.length == 0)
            throw new IllegalStateException("At least one CODE_AGENT_SECURITY_ROLES entry is required.");

        var user = User.withUsername(username)
                .password(passwordEncoder.encode(password))
                .roles(roles)
                .build();
        return new InMemoryUserDetailsManager(user);
    }
}
