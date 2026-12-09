<div align="center">

# Pet Zone — 3D E-commerce Platform

**A modern, high-performance pet store e-commerce platform built on a microservices architecture, featuring an interactive 3D shopping experience and a comprehensive administrative dashboard.**

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring%20Cloud-2025.1.5-6DB33F?style=flat-square&logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![Next.js](https://img.shields.io/badge/Next.js-16-000000?style=flat-square&logo=nextdotjs&logoColor=white)](https://nextjs.org/)
[![React](https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black)](https://react.dev/)
[![Three.js](https://img.shields.io/badge/Three.js-3D%20Viewer-000000?style=flat-square&logo=threedotjs&logoColor=white)](https://threejs.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7-DC382D?style=flat-square&logo=redis&logoColor=white)](https://redis.io/)
[![Apache Kafka](https://img.shields.io/badge/Apache%20Kafka-7.6.0-231F20?style=flat-square&logo=apachekafka&logoColor=white)](https://kafka.apache.org/)
[![Keycloak](https://img.shields.io/badge/Keycloak-OIDC%20%2F%20OAuth2-4D4D4D?style=flat-square&logo=keycloak&logoColor=white)](https://www.keycloak.org/)
[![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=flat-square&logo=docker&logoColor=white)](https://www.docker.com/)

<br />

<img src="docs/images/hero-client.jpg" alt="Pet Zone Client Storefront" width="100%" />

</div>

---

## Table of Contents

- [Overview](#overview)
- [Key Features](#key-features)
- [System Architecture](#system-architecture)
- [Technologies Used](#technologies-used)
- [Project Structure](#project-structure)
- [Observability & Performance](#observability--performance)
- [Endpoints & Ports](#endpoints--ports)
- [API Gateway Routes Summary](#api-gateway-routes-summary)

---

## Overview

**Pet Zone** delivers an immersive e-commerce experience for pet stores by combining a **Next.js + Three.js** 3D storefront with a resilient **Spring Boot** microservices backend. The platform is designed for high throughput, distributed data consistency, and real-time observability.

### Key Features

- **Interactive 3D Experience** — Realistic 3D pet viewing and product exploration powered by Three.js and Tripo 3D models.
- **Identity & Access Management** — Centralized authentication, OAuth2/OIDC, and role-based access control (RBAC) with Keycloak and JWT.
- **Pet & Product Management** — Full catalog management with atomic stock control, Redis caching, and trigram-indexed filtering.
- **Resilient Order Processing** — Distributed order lifecycle with reservation compensation and inventory safety.
- **Integrated Payment** — Multi-provider payment gateway integration featuring VNPay.
- **Event-Driven Notifications** — Asynchronous email and transactional notifications via Apache Kafka.
- **Analytics & Reporting** — Real-time sales statistics, revenue metrics, and order tracking.
- **Cloud Media Storage** — High-speed media and 3D asset delivery via Cloudinary.

---

## System Architecture

```mermaid
flowchart TD
    Client["Client App (Next.js 16 · :3000)"] --> GW["API Gateway (Spring Cloud Gateway · :8090)"]
    Admin["Admin Dashboard (Next.js 16 · :3001)"] --> GW

    GW --> User["User Service (:8081)"]
    GW --> Pet["Pet Service (:8082)"]
    GW --> Order["Order Service (:8084)"]
    GW --> Payment["Payment Service (:8085)"]
    GW --> Notif["Notification Service (:8086)"]
    GW --> Stats["Statistics Service (:8087)"]

    User & Pet & Order & Payment & Notif & Stats --> PG[("PostgreSQL 16 (:5433)")]
    Pet & Order --> Redis[("Redis 7 & Redisson (:6379)")]
    Order & Payment & Notif & Stats --> Kafka[["Apache Kafka (:9092)"]]
    GW & User --> KC["Keycloak IAM (:8088)"]
```

### Application Layers

- **Frontend Client (`frontend-client`)**: Customer-facing storefront built with Next.js 16 App Router, React 19, Tailwind CSS, and Three.js 3D viewer.
- **Frontend Admin (`frontend-admin`)**: Administrative management dashboard built with Next.js 16 App Router, React 19, and Recharts.
- **Infrastructure Services**: Keycloak (`8088`) for IAM, Kafka UI (`8080`) for cluster monitoring, and Zookeeper (`2181`) for Kafka coordination.

---

## Technologies Used

### Backend

| Component | Technology / Version |
|---|---|
| **Language** | Java 21 |
| **Framework** | Spring Boot 4.0.2, Spring Framework 7.0.x |
| **API Gateway** | Spring Cloud 2025.1.5 (Spring Cloud Gateway 5.0.x) |
| **Security & IAM** | Keycloak (latest), Spring Security 7.0.x, JWT |
| **Database** | PostgreSQL 16 |
| **Cache & Distributed Lock** | Redis 7, Redisson |
| **Message Broker** | Apache Kafka 7.6.0 (Confluent Platform) |
| **Build Tool** | Maven |

### Frontend & DevOps

| Layer | Technologies |
|---|---|
| **Client App** | Next.js 16, React 19, TypeScript, Tailwind CSS, Three.js, Lucide React |
| **Admin App** | Next.js 16 App Router, React 19, TypeScript, Tailwind CSS, Recharts, Axios |
| **DevOps & Cloud** | Docker & Docker Compose, GitHub Actions CI/CD, Cloudinary |

---

## Project Structure

```text
pet-zone/
├── api-gateway/              # Spring Cloud API Gateway (Port 8090)
├── user-service/             # User & profile management service (Port 8081)
├── pet-service/              # Pet catalog & stock management service (Port 8082)
├── order-service/            # Order creation & lifecycle service (Port 8084)
├── payment-service/          # VNPay & transaction payment service (Port 8085)
├── notification-service/     # Event-driven email notification service (Port 8086)
├── statistics-service/       # Business analytics & revenue metrics service (Port 8087)
├── frontend-client/          # Customer storefront (Next.js 16 App Router)
├── frontend-admin/           # Administrative dashboard (Next.js 16 App Router)
├── postgres-init/            # PostgreSQL database initialization scripts
├── docker-compose.yml        # Local Docker orchestration
└── .env.example              # Environment variables template
```

---

## Observability & Performance

`pet-service`, `order-service`, and `api-gateway` expose Micrometer metrics at `/actuator/prometheus` and propagate `X-Correlation-Id` across HTTP calls for distributed tracing.

- **Prometheus**: `http://localhost:9090`
- **Grafana**: `http://localhost:3001` (`admin` / `admin`) — Dashboard: *"Pet Zone - Service Observability"*

### Benchmark Highlights (Local `k6` Run · 2026-12-07)

| Endpoint | Optimization | Result |
|---|---|---|
| `GET /public/pets/{id}` | Redis cache | `p95`: `4.26ms` → `3.93ms` · `8,539` → `8,993 req/s` |
| `GET /public/pets/filter` | PostgreSQL trigram index (50k rows) | `p95`: `29.37ms` → `3.09ms` (~`9.5x` faster) |
| `POST /public/order/create` | 5 VUs / 15s | `299.64 req/s` · `p95`: `25.12ms` · `0%` errors |

---

## Endpoints & Ports

### Backend Services

| Service | Port | Local URL | Description |
|---|---|---|---|
| **API Gateway** | `8090` | `http://localhost:8090` | Central entry point & routing |
| **User Service** | `8081` | `http://localhost:8081` | User profile & authentication |
| **Pet Service** | `8082` | `http://localhost:8082` | Pet catalog & inventory management |
| **Order Service** | `8084` | `http://localhost:8084` | Order processing & reservation |
| **Payment Service** | `8085` | `http://localhost:8085` | VNPay integration & payment lifecycle |
| **Notification Service** | `8086` | `http://localhost:8086` | Event-driven email notifications |
| **Statistics Service** | `8087` | `http://localhost:8087` | Revenue & analytics dashboard data |

### Infrastructure

| Service | Port | URL | Credentials |
|---|---|---|---|
| **Keycloak** | `8088` | `http://localhost:8088` | `admin` / `admin` |
| **Kafka UI** | `8080` | `http://localhost:8080` | — |
| **PostgreSQL** | `5433` | `localhost:5433` | `postgres` / `postgres` |
| **Redis** | `6379` | `localhost:6379` | — |
| **Prometheus** | `9090` | `http://localhost:9090` | — |
| **Grafana** | `3001` | `http://localhost:3001` | `admin` / `admin` |

### Frontend Applications

| Application | Port | Local URL | Technology |
|---|---|---|---|
| **Client App** | `3000` | `http://localhost:3000` | Next.js 16, Three.js 3D |
| **Admin Dashboard** | `3001` | `http://localhost:3001` | Next.js 16, Recharts |

---

## API Gateway Routes Summary

All client requests route through the API Gateway at `http://localhost:8090`.

<details>
<summary><strong>Public Endpoints</strong></summary>

```http
POST   /api/auth/login
POST   /api/auth/register
GET    /api/pets
GET    /api/pets/{id}
GET    /api/products
GET    /api/products/{id}
```

</details>

<details>
<summary><strong>Protected Endpoints (Requires Bearer JWT)</strong></summary>

```http
# User Management
GET    /api/users/profile
PUT    /api/users/profile
GET    /api/users/{id}

# Pet & Product Management
POST   /api/pets
PUT    /api/pets/{id}
DELETE /api/pets/{id}

# Order Management
GET    /api/orders
POST   /api/orders
GET    /api/orders/{id}
PUT    /api/orders/{id}/cancel

# Payment
POST   /api/payments/create
GET    /api/payments/callback/vnpay

# Statistics (Admin Role Only)
GET    /api/statistics/dashboard
GET    /api/statistics/revenue
GET    /api/statistics/orders
```

</details>
