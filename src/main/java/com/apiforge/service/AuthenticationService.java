package com.apiforge.service;

import com.apiforge.dto.LoginRequest;
import com.apiforge.dto.LoginResponse;
import com.apiforge.exception.InvalidRequestException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Service
public class AuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final LoginRateLimiter loginRateLimiter;

    public AuthenticationService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            LoginRateLimiter loginRateLimiter) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.loginRateLimiter = loginRateLimiter;
    }

    public LoginResponse login(LoginRequest request, String clientIp) {
        loginRateLimiter.checkRequest(clientIp, request.email());
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException(
                    "Password exceeds the maximum supported encoded length");
        }
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        String token = jwtService.createToken(
                authentication.getName(), authentication.getAuthorities());
        return new LoginResponse(token, "Bearer", jwtService.getTokenLifetimeSeconds());
    }
}
