# FitPulse Platform

[![Java 21](https://img.shields.io/badge/Java-21%20LTS-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot 3.3.4](https://img.shields.io/badge/Spring_Boot-3.3.4-6DB33F?logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![React 19](https://img.shields.io/badge/React-19.2-61DAFB?logo=react&logoColor=black)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.x%2F6.x-3178C6?logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![Vite 8](https://img.shields.io/badge/Vite-8.x-646CFF?logo=vite&logoColor=white)](https://vitejs.dev/)
[![Tailwind CSS v4](https://img.shields.io/badge/Tailwind-v4-06B6D4?logo=tailwindcss&logoColor=white)](https://tailwindcss.com/)
[![Three.js](https://img.shields.io/badge/Three.js-WebGL_3D-000000?logo=three.js&logoColor=white)](https://threejs.org/)

**FitPulse** is a full-stack, enterprise-grade athletic performance tracking and clinical wellness platform featuring role-based athlete and administrator dashboards, interactive 3D WebGL visualizations, a polymorphic MET calorie estimation engine, native Jakarta Servlets backed by JDBC transactions, and Spring Security JWT/RBAC governance.

---

## System Architecture

```text
JAVA_PROJECT/
├── .github/
│   └── workflows/
│       └── ci.yml                 # GitHub Actions CI (Java 21 Maven, Node/Express, Vite frontend)
├── frontend/                      # React 19, TypeScript, Vite 8, Tailwind CSS v4, Three.js
│   ├── public/
│   ├── src/
│   │   ├── components/            # UI & 3D WebGL components (ActivityOrb, ThreePieChart, etc.)
│   │   ├── context/               # Auth & Toast providers
│   │   ├── pages/                 # Athlete & Admin route pages
│   │   ├── services/              # Typed REST API client
│   │   └── types/                 # Shared TypeScript domain interfaces
│   ├── package.json
│   └── vite.config.ts
├── backend/
│   ├── java-spring/               # Java 21, Spring Boot 3.3.4, Jakarta Servlets, Spring Security 6, JDBC/JPA
│   │   ├── src/main/java/com/fitpulse/
│   │   │   ├── config/            # SecurityConfig, ServletConfig, OpenApiConfig
│   │   │   ├── controller/        # Spring REST & Thymeleaf controllers
│   │   │   ├── dto/               # Request/response DTOs (UserResponseDto, WorkoutDtos, etc.)
│   │   │   ├── jdbc/              # Parameterized PreparedStatement DAOs & ACID transactions
│   │   │   ├── model/             # JPA domain entities & enums
│   │   │   ├── security/          # JwtTokenProvider, JwtAuthenticationFilter, handlers
│   │   │   ├── service/           # Service layer & JDBC service implementations
│   │   │   ├── servlet/           # UserServlet, WorkoutServlet, ChallengeServlet
│   │   │   └── strategy/          # Polymorphic MET calorie estimation strategies
│   │   ├── src/main/resources/
│   │   │   ├── application.yml
│   │   │   └── application-prod.yml
│   │   └── pom.xml
│   ├── node-express/              # Node.js / Express REST API, Prisma ORM, Zod, E2E test suite
│   │   ├── prisma/
│   │   ├── src/
│   │   ├── package.json
│   │   └── test-e2e.ts
│   ├── .env.example               # Shared backend environment configuration template
│   └── README.md
├── database/                      # Shared Prisma/SQL schema and seed data
├── docs/                          # Architecture, API, database, security & rubric documentation
├── api/                           # Vercel serverless adapter (for optional Express deployment)
├── package.json                   # Root workspace scripts (concurrently)
├── vercel.json                    # Vercel monorepo frontend build & SPA rewrite configuration
├── .vercelignore                  # Excludes backend/docs/api from frontend-only Vercel deploys
├── docker-compose.yml             # Multi-service local container orchestration
└── .gitignore
```

### Layered Request Flow
- **Spring MVC REST & Native Jakarta Servlets**:
  `HTTP Request → SecurityFilterChain (CorsFilter + JwtAuthenticationFilter) → Controller / HttpServlet → Service Layer → JDBC DAO (PreparedStatement + ACID commit/rollback) / JPA Repository → Database → DTO JSON Response`

---

## Core Features

- **Set-by-Set Workout Console & Telemetry**: Resistance and cardio session logging, live volume load aggregation (kg), rest interval timers, and polymorphic MET calorie estimation (`StrengthCalorieStrategy`, `CardioCalorieStrategy`, `HiitCalorieStrategy`, `YogaCalorieStrategy`, `SwimmingCalorieStrategy`).
- **3D WebGL Visualizations**: Interactive Three.js canvases (`ActivityOrb`, `MuscleAnatomy3D`, `HolographicBadge3D`, `AdminGlobe3D`, `ThreeBarChart`, `ThreePieChart`, `InteractiveProfileAvatar`).
- **Personal Goals & Community Challenges**: Automated goal evaluation on workout log, challenge enrollment with atomic duplicate protection, progress tracking, XP rewards, and community leaderboards.
- **Enterprise Admin Governance**: Role-based administrative dashboard with user directory management, role elevation/demotion, account status toggles, content moderation queue (`PENDING` / `APPROVED` / `REJECTED`), persistent system settings, and immutable audit logs.

---

## Security Hardening & Audit Resolutions

All security review findings across `backend/java-spring` have been remediated:

1. **Servlet Authentication & Granular RBAC (`SecurityConfig.java`, `ServletConfig.java`, `ServletSecurityHelper.java`)**
   - Removed the blanket `.requestMatchers("/servlet/**", "/api/servlet/**").permitAll()` exemption.
   - Restricted user-management and admin servlet routes (`/servlet/admin/**`, `/api/servlet/admin/**`, `/api/v1/servlets/admin/**`, `/servlet/users/**`, `/api/servlet/users/**`, `/api/v1/servlets/users/**`) and challenge mutations (`PUT`/`DELETE` on `/servlet/challenges/**`, `/api/servlet/challenges/**`, `/api/v1/servlets/challenges/**`) to `ROLE_ADMIN`.
   - Protected workout, goal, and challenge athlete servlet routes with `hasAnyRole("USER", "ADMIN")` and enforced `.anyRequest().authenticated()` as the fallback guard.
2. **IDOR & Record Ownership Verification (`WorkoutServlet.java`, `ChallengeServlet.java`, `WorkoutJdbcService.java`, `WorkoutJdbcDao.java`)**
   - Extracts caller identity and roles exclusively from `SecurityContextHolder` / `HttpServletRequest.getUserPrincipal()`.
   - Non-admin callers (`ROLE_USER`) cannot forge or reassign `userId` in workout `POST`/`PUT` payloads, cannot query other athletes' workouts (`403 Forbidden`), and cannot update or delete records they do not own (`WHERE id = ? AND user_id = ?`).
   - Challenge creation/modification/deletion requires `ROLE_ADMIN`, and challenge enrollment enforces caller ownership unless `ROLE_ADMIN`.
3. **Credential & Entity Projection Isolation (`UserResponseDto.java`, `UserServlet.java`, `AuthController.java`, `AdminController.java`)**
   - Replaced direct `User` entity serialization with `UserResponseDto`, omitting `password`, `passwordHash`, `isDeleted`, and lazy entity collections.
   - Added `@JsonIgnoreProperties` safeguards on `Workout.user` and self-deletion/self-demotion/self-deactivation guards in `UserServlet`.
4. **Externalized & Rotated JWT Signing Keys (`application.yml`, `application-prod.yml`, `JwtTokenProvider.java`, `docker-compose.yml`)**
   - Externalized `app.jwt.secret` via `${JWT_SECRET:${FITPULSE_JWT_SECRET:...}}`, rotated out all exposed legacy development secrets, and enforced fail-fast validation rejecting weak (`< 32` bytes), disallowed, or fallback secrets when `prod`/`production` profiles are active.
5. **Strict CORS Origin Allowlisting (`SecurityConfig.java`, `application.yml`, `application-prod.yml`)**
   - Removed wildcard `allowedOriginPatterns("*")` with `allowCredentials(true)`.
   - Configured `CorsConfigurationSource` with explicit trusted origins loaded from `app.cors.allowed-origins` (`CORS_ALLOWED_ORIGINS`) and startup validation rejecting any wildcard `*`.

---

## Visual Showcase

| Athlete Biomechanics Dashboard | Challenges & Leaderboard | Admin Control Panel |
| :---: | :---: | :---: |
| ![Athlete Dashboard](docs/screenshots/athlete_dashboard.png) | ![Challenges Leaderboard](docs/screenshots/challenges_leaderboard.png) | ![Admin Dashboard](docs/screenshots/admin_dashboard.png) |

---

## Local Setup & Running

### Prerequisites
- **Node.js**: v20+ and **npm**: v9+
- **Java**: JDK 21 LTS and **Maven**: v3.8+ (for `backend/java-spring`)

### 1. Install Dependencies
```bash
npm install
npm --prefix frontend install
npm --prefix backend/node-express install
```

### 2. Frontend (`frontend/`)
```bash
npm --prefix frontend run dev      # http://localhost:5173
npm --prefix frontend run lint     # Oxlint checks
npm --prefix frontend run build    # TypeScript check (tsc -b) + Vite production build
```

### 3. Java Spring Boot & Servlets (`backend/java-spring/`)
```bash
cd backend/java-spring
mvn spring-boot:run                # Starts on http://localhost:8080
mvn test                           # Runs JUnit 5, Mockito & MockMvc security tests
```
- **Swagger / OpenAPI UI**: `http://localhost:8080/swagger-ui.html`
- **H2 Console (dev only)**: `http://localhost:8080/h2-console` (`jdbc:h2:mem:fitpulsedb`)

### 4. Node.js / Express API (`backend/node-express/`)
```bash
npm run db:push
npm run db:seed
npm run dev                        # Runs Node backend (:5000) + Vite frontend (:5173) concurrently
npm test                           # Runs backend/node-express/test-e2e.ts
```

### Demo Credentials
| Role | Email | Password |
| :--- | :--- | :--- |
| **Athlete (`USER`)** | `sarah@fitpulse.com` | `User123!` |
| **Administrator (`ADMIN`)** | `admin@fitpulse.com` | `Admin123!` |

---

## Deployment & CI/CD

### Vercel (Frontend Monorepo)
Configured via root [vercel.json](vercel.json) and [.vercelignore](.vercelignore):
- **Build Command**: `cd frontend && npm install && npm run build`
- **Output Directory**: `frontend/dist`
- **Framework**: `vite`
- **SPA Routing**: Rewrites all routes to `/index.html`
- **Environment Variable**: Set `VITE_API_URL` (see `frontend/.env.production`) to your deployed backend base URL. Leave Vercel Project Settings → Root Directory empty (`.`).

### Production Backend Environment Variables
Set the following in your production environment (`SPRING_PROFILES_ACTIVE=prod` for Spring Boot):
```env
JWT_SECRET=<cryptographically-random-256bit-or-higher-secret>
JWT_EXPIRATION_MS=604800000
JWT_ISSUER=fitpulse-enterprise-spring
CORS_ALLOWED_ORIGINS=https://your-frontend-domain.vercel.app
```

### GitHub Actions CI
[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs automated checks across all three modules on pushes and pull requests to `main` and `develop`:
- **`java-spring`**: `mvn -B test` on JDK 21
- **`node-express`**: `npm ci && npm run build` on Node 20
- **`frontend`**: `npm ci && npm run lint && npm run build` on Node 20

---

## Documentation Hub

- [Problem & Solution Design](docs/PROBLEM_AND_SOLUTION_DESIGN.md)
- [System Architecture Manual](docs/ARCHITECTURE.md)
- [Database Schema Specification](docs/DATABASE_SCHEMA.md)
- [REST API & Servlet Specification](docs/API_DOCUMENTATION.md)
- [Security Audit & Compliance](docs/SECURITY_AUDIT_AND_COMPLIANCE.md)
- [Core Java & Spring Boot Manual](backend/java-spring/README.md)
- [Backend Services Overview](backend/README.md)
- [Frontend Client Guide](frontend/README.md)
- [Team Responsibilities & Contributions](docs/TEAM_RESPONSIBILITIES_AND_CONTRIBUTIONS.md)
- [Technical Viva Q&A Manual](docs/VIVA_QUESTIONS_AND_ANSWERS.md)
- [GUVI / HCL Assessment Rubric Mapping](docs/GUVI_HCL_RUBRIC_MAPPING.md)

---

## License
Distributed under the **MIT License**.
