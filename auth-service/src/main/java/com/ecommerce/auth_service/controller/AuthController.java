package com.ecommerce.auth_service.controller;

import com.ecommerce.auth_service.dto.AuthRequest;
import com.ecommerce.auth_service.dto.AuthResponse;
import com.ecommerce.auth_service.dto.TenantRequest;
import com.ecommerce.auth_service.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/tenants")
    public ResponseEntity<AuthResponse> createTenant(@Valid @RequestBody TenantRequest request,
                                                     HttpServletResponse response) {
        AuthService.TokenBundle bundle = authService.createTenantWithAdmin(request);
        setRefreshCookie(response, bundle.rawRefreshToken());
        return ResponseEntity.ok(bundle.response());
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody AuthRequest request,
                                                 HttpServletResponse response) {
        AuthService.TokenBundle bundle = authService.registerCustomer(request);
        setRefreshCookie(response, bundle.rawRefreshToken());
        return ResponseEntity.ok(bundle.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request,
                                              HttpServletResponse response) {
        AuthService.TokenBundle bundle = authService.login(request);
        setRefreshCookie(response, bundle.rawRefreshToken());
        return ResponseEntity.ok(bundle.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest request,
                                                HttpServletResponse response) {
        String rawToken = extractRefreshCookie(request);
        AuthService.TokenBundle bundle = authService.rotateRefreshToken(rawToken);
        setRefreshCookie(response, bundle.rawRefreshToken());
        return ResponseEntity.ok(bundle.response());
    }

    @PostMapping("/switch-tenant")
    public ResponseEntity<AuthResponse> switchTenant(@RequestParam String email,
                                                     @RequestParam UUID targetTenantId,
                                                     HttpServletResponse response) {
        AuthService.TokenBundle bundle = authService.switchTenant(email, targetTenantId);
        setRefreshCookie(response, bundle.rawRefreshToken());
        return ResponseEntity.ok(bundle.response());
    }

    private void setRefreshCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = ResponseCookie.from("refresh_token", token)
                .httpOnly(true)
                .secure(false)
                .path("/api/auth")
                .maxAge(Duration.ofDays(7))
                .sameSite("Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            throw new IllegalArgumentException("No cookies found");
        }
        return Arrays.stream(request.getCookies())
                .filter(c -> "refresh_token".equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Refresh token cookie missing"));
    }
}
