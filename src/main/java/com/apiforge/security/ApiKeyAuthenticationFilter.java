package com.apiforge.security;

import com.apiforge.dto.ApiErrorResponse;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.regex.Pattern;

public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private static final String API_KEY_HEADER = "X-API-Key";
    private static final Pattern API_CATALOG_READ_PATH =
            Pattern.compile("/api/apis(?:/[0-9]+)?");

    private final AuthenticationManager authenticationManager;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthenticationFilter(
            AuthenticationManager authenticationManager, ObjectMapper objectMapper) {
        this.authenticationManager = authenticationManager;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String apiKey = request.getHeader(API_KEY_HEADER);
        String authorization = request.getHeader("Authorization");
        boolean hasApiKey = apiKey != null && !apiKey.isBlank();
        boolean hasAuthorization = authorization != null && !authorization.isBlank();

        if (hasApiKey && hasAuthorization) {
            SecurityContextHolder.clearContext();
            writeError(response, HttpStatus.BAD_REQUEST, "Provide one authentication credential");
            return;
        }
        if (!hasApiKey || !isPermittedCatalogRead(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication;
        ApiKeyAuthenticationToken authenticationRequest =
                ApiKeyAuthenticationToken.unauthenticated(apiKey);
        try {
            authentication = authenticationManager.authenticate(authenticationRequest);
        } catch (AuthenticationException exception) {
            SecurityContextHolder.clearContext();
            writeError(response, HttpStatus.UNAUTHORIZED, "Invalid API key");
            return;
        } finally {
            authenticationRequest.eraseCredentials();
        }

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        filterChain.doFilter(request, response);
    }

    private boolean isPermittedCatalogRead(HttpServletRequest request) {
        String contextPath = request.getContextPath();
        String path = request.getRequestURI().substring(contextPath.length());
        return "GET".equals(request.getMethod()) && API_CATALOG_READ_PATH.matcher(path).matches();
    }

    private void writeError(
            HttpServletResponse response, HttpStatus status, String message) throws IOException {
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
