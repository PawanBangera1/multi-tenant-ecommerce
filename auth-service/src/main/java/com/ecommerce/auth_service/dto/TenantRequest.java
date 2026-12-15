package com.ecommerce.auth_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record TenantRequest(
    @NotBlank String storeName,
    @NotBlank String subdomain,
    @NotBlank @Email String adminEmail,
    @NotBlank String adminPassword
) {}
