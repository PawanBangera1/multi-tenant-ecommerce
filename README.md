# Multi-Tenant E-Commerce Backend

A scalable, enterprise-grade multi-tenant e-commerce backend built with a polyglot microservices architecture. Designed to isolate storefront data per tenant (`tenant_id`) while supporting distributed rate limiting, RBAC, token rotation, and event-driven order processing.

---

## System Architecture

### Microservices & Tech Stack

| Service | Language / Framework | Database / Store | Responsibilities |
| :--- | :--- | :--- | :--- |
| **API Gateway** | Node.js (Express / Fastify) | Redis | Single entry point, request routing, JWT verification, `X-Tenant-ID` context injection, and distributed rate limiting |
| **Auth & Tenant Service** | Java 21 (Spring Boot 3, Spring Security) | PostgreSQL | Tenant onboarding, user registration/login, RBAC, multi-store context switching, and `HttpOnly` refresh token rotation |
| **Product & Inventory Service** | Node.js (Express / TypeScript) | MongoDB + Redis | Tenant-isolated product catalogs with flexible attributes, stock management, and Redis read caching |
| **Order & Payment Service** | Java 21 (Spring Boot 3) | PostgreSQL | ACID-compliant checkout transactions, order state lifecycle, and asynchronous event publishing |
| **Message Broker** | RabbitMQ / Apache Kafka | — | Asynchronous event-driven decoupling for order confirmation, audit logs, and notifications |

---

## Key Architectural Highlights

### 1. Multi-Tenancy & Data Isolation
* **Tenant-Scoped Identity:** Every storefront is registered as a `Tenant` with a unique `subdomain` and `plan_tier`.
* **Multi-Store Access & Switching:** Users can belong to multiple stores independently via a composite unique constraint `(tenant_id, email)` and switch their active storefront context on the fly.
* **Gateway Context Propagation:** Access JWTs carry `user_id`, active `tenant_id`, and `role` claims. The API Gateway validates the token and forwards the `X-Tenant-ID` header downstream so every database query remains strictly scoped.

### 2. Authentication & Token Rotation Security
* **Stateless Access Tokens:** Short-lived JWTs signed with HS256 for fast verification at the API Gateway.
* **HttpOnly Refresh Cookies & Reuse Detection:** Long-lived refresh tokens are stored in `HttpOnly` cookies (never `localStorage`) and tracked in PostgreSQL with a `family_id`. Rotating a refresh token invalidates the previous token; if a revoked token is ever reused, the entire token family is immediately invalidated.

### 3. Traffic Control & Caching (Redis)
* **Rate Limiting:** Enforced at the API Gateway using Redis keys (`ratelimit:{tenant_id}:{client_id}`) aligned with each tenant's `plan_tier`.
* **Catalog Read Caching:** Hot product queries are cached in Redis (`catalog:{tenant_id}:products`) to minimize MongoDB read latency.

---

## Database Schemas

### Auth & Tenant Service (PostgreSQL)
* **`tenants`**: `id` (UUID PK), `store_name`, `subdomain` (Unique), `plan_tier`, `created_at`, `updated_at`
* **`roles`**: `id` (UUID PK), `name` (`ADMIN`, `CUSTOMER`), `created_at`, `updated_at`
* **`users`**: `id` (UUID PK), `tenant_id` (FK), `role_id` (FK), `email`, `password_hash` (BCrypt), `is_active`, `created_at`, `updated_at` — *Unique `(tenant_id, email)`*
* **`refresh_tokens`**: `id` (UUID PK), `user_id` (FK), `tenant_id` (FK), `token` (Unique), `family_id`, `expires_at`, `revoked`, `created_at`, `updated_at`

### Order Service (PostgreSQL)
* **`orders`**: `id` (UUID PK), `tenant_id`, `user_id`, `total_amount`, `status` (`PENDING`, `PAID`, `SHIPPED`, `CANCELLED`), `created_at`
* **`order_items`**: `id` (UUID PK), `order_id` (FK), `product_id` (MongoDB ObjectId), `quantity`, `unit_price`

### Product Catalog Service (MongoDB)
* **`products` collection**: Scoped by `tenant_id` with a unique compound index on `{ tenant_id: 1, sku: 1 }` and dynamic `attributes` per product category.

---

## Repository Structure

```text
multi-tenant-ecommerce/
├── api-gateway/        # Node.js gateway + Redis rate limiter
├── auth-service/       # Spring Boot 3 Auth, RBAC & Tenant service
├── catalog-service/    # Node.js + MongoDB product catalog service
├── order-service/      # Spring Boot 3 transactional order service
└── README.md