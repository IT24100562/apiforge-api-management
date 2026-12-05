package com.apiforge.security;

import com.apiforge.config.ApiApplicationReadiness;
import com.apiforge.dto.ApiErrorResponse;
import com.apiforge.logging.CorrelationIdFilter;
import com.apiforge.service.ApiKeyService;
import com.apiforge.service.ApiKeyRateLimitService;
import com.apiforge.service.ApiRequestLogService;
import com.apiforge.service.ApiUserDetailsService;
import com.apiforge.service.JwtService;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.HttpMethod;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    public CorrelationIdFilter correlationIdFilter() {
        return new CorrelationIdFilter();
    }

    @Bean
    public FilterRegistrationBean<CorrelationIdFilter> correlationIdFilterRegistration(
            CorrelationIdFilter filter) {
        FilterRegistrationBean<CorrelationIdFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    public JwtAuthenticationFilter jwtAuthenticationFilter(
            JwtService jwtService, ApiUserDetailsService userDetailsService) {
        return new JwtAuthenticationFilter(jwtService, userDetailsService);
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public ApiKeyAuthenticationFilter apiKeyAuthenticationFilter(
            AuthenticationManager authenticationManager, ObjectMapper objectMapper) {
        return new ApiKeyAuthenticationFilter(authenticationManager, objectMapper);
    }

    @Bean
    public FilterRegistrationBean<ApiKeyAuthenticationFilter> apiKeyFilterRegistration(
            ApiKeyAuthenticationFilter filter) {
        FilterRegistrationBean<ApiKeyAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public ApiKeyRateLimitFilter apiKeyRateLimitFilter(
            ApiKeyRateLimitService rateLimitService,
            ObjectMapper objectMapper,
            ApiApplicationReadiness readiness) {
        return new ApiKeyRateLimitFilter(rateLimitService, objectMapper, readiness);
    }

    @Bean
    public FilterRegistrationBean<ApiKeyRateLimitFilter> apiKeyRateLimitFilterRegistration(
            ApiKeyRateLimitFilter filter) {
        FilterRegistrationBean<ApiKeyRateLimitFilter> registration =
                new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public ApiRequestLoggingFilter apiRequestLoggingFilter(
            ApiRequestLogService requestLogService, ApiKeyService apiKeyService) {
        return new ApiRequestLoggingFilter(requestLogService, apiKeyService);
    }

    @Bean
    public FilterRegistrationBean<ApiRequestLoggingFilter> apiRequestLoggingFilterRegistration(
            ApiRequestLoggingFilter filter) {
        FilterRegistrationBean<ApiRequestLoggingFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${apiforge.web.cors.allowed-origins:http://localhost:5173}")
            String configuredOrigins) {
        List<String> allowedOrigins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        if (allowedOrigins.isEmpty()
                || allowedOrigins.stream().anyMatch(origin -> origin.contains("*"))) {
            throw new IllegalArgumentException(
                    "At least one explicit CORS origin must be configured");
        }

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(
                List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(
                List.of("Authorization", "Content-Type", "X-API-Key", "X-Correlation-ID"));
        configuration.setExposedHeaders(List.of(
                "X-Correlation-ID",
                "RateLimit-Limit",
                "RateLimit-Remaining",
                "RateLimit-Reset",
                "Subscription-RateLimit-Limit",
                "Subscription-RateLimit-Remaining",
                "Subscription-RateLimit-Reset",
                "Retry-After"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(1800L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider(
            ApiUserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            @Qualifier("authenticationProvider") AuthenticationProvider authenticationProvider,
            ApiKeyAuthenticationProvider apiKeyAuthenticationProvider) {
        return new ProviderManager(List.of(authenticationProvider, apiKeyAuthenticationProvider));
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
            ApiKeyRateLimitFilter apiKeyRateLimitFilter,
            JwtAuthenticationFilter jwtAuthenticationFilter,
            ApiRequestLoggingFilter apiRequestLoggingFilter,
            @Qualifier("authenticationProvider") AuthenticationProvider authenticationProvider,
            ApiKeyAuthenticationProvider apiKeyAuthenticationProvider,
            ObjectMapper objectMapper) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            writeSecurityError(objectMapper, response, HttpStatus.UNAUTHORIZED,
                                    "Authentication is required");
                        })
                        .accessDeniedHandler((request, response, exception) ->
                                writeSecurityError(objectMapper, response, HttpStatus.FORBIDDEN,
                                        "Access is denied")))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/health", "/api/auth/login").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus").hasRole("ADMIN")
                        .requestMatchers("/actuator", "/actuator/**").denyAll()
                        .requestMatchers(HttpMethod.POST, "/api/api-keys").hasRole("DEVELOPER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/api-keys/*/usage",
                                "/api/api-keys/*/usage/summary")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers(HttpMethod.GET, "/api/api-keys")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers(HttpMethod.GET, "/api/api-keys/*/quota")
                        .hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.DELETE, "/api/api-keys/**")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers("/api/users/**", "/api/roles/**").hasRole("ADMIN")
                        .requestMatchers("/api/logs/**", "/api/dashboard/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/plans")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers("/api/plans", "/api/plans/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/subscriptions/*/plan")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/subscriptions", "/api/subscriptions/**")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers(HttpMethod.DELETE, "/api/subscriptions/**")
                        .hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.PATCH, "/api/subscriptions/*/review")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/apis/*/subscriptions")
                        .hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.PATCH, "/api/apis/*/lifecycle").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET,
                                "/api/apis/*/versions", "/api/apis/*/versions/*")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers(HttpMethod.POST, "/api/apis/*/versions")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/apis", "/api/apis/**")
                        .hasAnyRole("ADMIN", "DEVELOPER")
                        .requestMatchers(HttpMethod.POST, "/api/apis", "/api/apis/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/apis", "/api/apis/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/apis", "/api/apis/**")
                        .hasRole("ADMIN")
                        .requestMatchers("/api/apis/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                        .authenticationProvider(apiKeyAuthenticationProvider)
                        .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                        .addFilterBefore(apiRequestLoggingFilter, JwtAuthenticationFilter.class)
                        .addFilterAfter(apiKeyAuthenticationFilter, ApiRequestLoggingFilter.class)
                        .addFilterAfter(apiKeyRateLimitFilter, ApiKeyAuthenticationFilter.class)
                        .build();
    }

    private void writeSecurityError(
            ObjectMapper objectMapper,
            HttpServletResponse response,
            HttpStatus status,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), new ApiErrorResponse(
                LocalDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                Map.of()));
    }
}
