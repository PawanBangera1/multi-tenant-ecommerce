package com.ecommerce.auth_service.dto;

import java.util.UUID;

public record AuthResponse(
    String accessToken,
    UUID userId,
    UUID tenantId,
    String subdomain,
    String role
) {}
