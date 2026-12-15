package com.ecommerce.auth_service.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record AuthRequest(
    @NotBlank String subdomain,
    @NotBlank @Email String email,
    @NotBlank String password
) {}
