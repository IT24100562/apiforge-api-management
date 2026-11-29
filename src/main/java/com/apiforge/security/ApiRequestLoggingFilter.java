package com.apiforge.security;

import com.apiforge.service.ApiKeyService;
import com.apiforge.service.ApiRequestLogService;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

public class ApiRequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(ApiRequestLoggingFilter.class);

    private final ApiRequestLogService requestLogService;
    private final ApiKeyService apiKeyService;

    public ApiRequestLoggingFilter(
            ApiRequestLogService requestLogService, ApiKeyService apiKeyService) {
        this.requestLogService = requestLogService;
        this.apiKeyService = apiKeyService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return true;
        }
        String contextPath = request.getContextPath();
        String requestPath = request.getRequestURI().substring(contextPath.length());
        return !requestPath.equals("/api") && !requestPath.startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        long startTime = System.nanoTime();
        boolean requestFailed = false;
        try {
            filterChain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException exception) {
            requestFailed = true;
            throw exception;
        } finally {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String username = authentication != null
                    && authentication.isAuthenticated()
                    && authentication.getPrincipal() instanceof UserDetails userDetails
                    ? userDetails.getUsername()
                    : null;
            int statusCode = requestFailed ? HttpServletResponse.SC_INTERNAL_SERVER_ERROR : response.getStatus();
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startTime);
            String path = request.getRequestURI().substring(request.getContextPath().length());

            try {
                if (authentication instanceof ApiKeyAuthenticationToken apiKeyAuthentication
                        && authentication.isAuthenticated()
                        && apiKeyAuthentication.getApiKeyId() != null
                        && apiKeyAuthentication.getOwnerId() != null) {
                    apiKeyService.recordUsage(
                            apiKeyAuthentication.getApiKeyId(),
                            request.getMethod(),
                            path,
                            statusCode,
                            durationMs,
                            Instant.now());
                }
            } catch (RuntimeException exception) {
                logger.warn("Unable to persist API key usage for {} request", request.getMethod());
            }

            try {
                requestLogService.record(
                        username,
                        request.getMethod(),
                        path,
                        statusCode,
                        durationMs,
                        request.getRemoteAddr());
            } catch (RuntimeException exception) {
                logger.warn("Unable to persist API request log for {} request", request.getMethod());
            }
        }
    }
}
