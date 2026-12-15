package com.ecommerce.auth_service.service;

import com.ecommerce.auth_service.dto.AuthRequest;
import com.ecommerce.auth_service.dto.AuthResponse;
import com.ecommerce.auth_service.dto.TenantRequest;
import com.ecommerce.auth_service.entity.RefreshToken;
import com.ecommerce.auth_service.entity.Role;
import com.ecommerce.auth_service.entity.Tenant;
import com.ecommerce.auth_service.entity.User;
import com.ecommerce.auth_service.repository.RefreshTokenRepository;
import com.ecommerce.auth_service.repository.RoleRepository;
import com.ecommerce.auth_service.repository.TenantRepository;
import com.ecommerce.auth_service.repository.UserRepository;
import com.ecommerce.auth_service.security.JwtUtil;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
public class AuthService {

    public record TokenBundle(AuthResponse response, String rawRefreshToken) {}

    private final TenantRepository tenantRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public AuthService(TenantRepository tenantRepository,
                       RoleRepository roleRepository,
                       UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtUtil jwtUtil) {
        this.tenantRepository = tenantRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
    }

    @Transactional
    public TokenBundle createTenantWithAdmin(TenantRequest request) {
        if (tenantRepository.existsBySubdomain(request.subdomain().toLowerCase())) {
            throw new IllegalArgumentException("Subdomain already taken");
        }

        Tenant tenant = new Tenant();
        tenant.setStoreName(request.storeName());
        tenant.setSubdomain(request.subdomain().toLowerCase());
        tenant = tenantRepository.save(tenant);

        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role missing"));

        User admin = new User();
        admin.setTenant(tenant);
        admin.setRole(adminRole);
        admin.setEmail(request.adminEmail().toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(request.adminPassword()));
        admin = userRepository.save(admin);

        return issueTokenBundle(admin, tenant, UUID.randomUUID());
    }

    @Transactional
    public TokenBundle registerCustomer(AuthRequest request) {
        Tenant tenant = tenantRepository.findBySubdomain(request.subdomain().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Store not found"));

        if (userRepository.existsByTenantIdAndEmail(tenant.getId(), request.email().toLowerCase())) {
            throw new IllegalArgumentException("Email already registered for this store");
        }

        Role customerRole = roleRepository.findByName("CUSTOMER")
                .orElseThrow(() -> new IllegalStateException("CUSTOMER role missing"));

        User customer = new User();
        customer.setTenant(tenant);
        customer.setRole(customerRole);
        customer.setEmail(request.email().toLowerCase());
        customer.setPasswordHash(passwordEncoder.encode(request.password()));
        customer = userRepository.save(customer);

        return issueTokenBundle(customer, tenant, UUID.randomUUID());
    }

    @Transactional
    public TokenBundle login(AuthRequest request) {
        Tenant tenant = tenantRepository.findBySubdomain(request.subdomain().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Store not found"));

        User user = userRepository.findByTenantIdAndEmail(tenant.getId(), request.email().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }

        return issueTokenBundle(user, tenant, UUID.randomUUID());
    }

    @Transactional
    public TokenBundle rotateRefreshToken(String rawToken) {
        RefreshToken existing = refreshTokenRepository.findByToken(rawToken)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        if (existing.isRevoked()) {
            refreshTokenRepository.revokeAllByFamilyId(existing.getFamilyId());
            throw new SecurityException("Refresh token reuse detected. Please log in again.");
        }

        if (existing.getExpiresAt().isBefore(Instant.now())) {
            existing.setRevoked(true);
            refreshTokenRepository.save(existing);
            throw new IllegalArgumentException("Refresh token expired");
        }

        existing.setRevoked(true);
        refreshTokenRepository.save(existing);

        return issueTokenBundle(existing.getUser(), existing.getTenant(), existing.getFamilyId());
    }

    @Transactional
    public TokenBundle switchTenant(String email, UUID targetTenantId) {
        Tenant targetTenant = tenantRepository.findById(targetTenantId)
                .orElseThrow(() -> new IllegalArgumentException("Target store not found"));

        User targetUser = userRepository.findByTenantIdAndEmail(targetTenantId, email.toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("User does not have access to this store"));

        return issueTokenBundle(targetUser, targetTenant, UUID.randomUUID());
    }

    private TokenBundle issueTokenBundle(User user, Tenant tenant, UUID familyId) {
        String accessToken = jwtUtil.generateAccessToken(
                user.getId(),
                tenant.getId(),
                user.getRole().getName()
        );

        String rawRefreshToken = UUID.randomUUID() + "." + UUID.randomUUID();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user);
        refreshToken.setTenant(tenant);
        refreshToken.setToken(rawRefreshToken);
        refreshToken.setFamilyId(familyId);
        refreshToken.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        refreshTokenRepository.save(refreshToken);

        AuthResponse response = new AuthResponse(
                accessToken,
                user.getId(),
                tenant.getId(),
                tenant.getSubdomain(),
                user.getRole().getName()
        );

        return new TokenBundle(response, rawRefreshToken);
    }
}
