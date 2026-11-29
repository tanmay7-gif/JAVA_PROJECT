# FitPulse Backend Services

This directory houses both backend implementations of the **FitPulse Enterprise** platform side by side:

## Directory Structure

```text
backend/
├── java-spring/     # Enterprise Java 21 + Spring Boot 3.3.4 + Jakarta Servlets + JDBC/JPA
├── node-express/    # Node.js + Express + TypeScript + Prisma ORM API
├── .env.example     # Shared backend environment configuration template
└── README.md
```

## 1. Java Spring Boot & Native Servlets (`backend/java-spring/`)
- **Stack**: Java 21 LTS, Spring Boot 3.3.4, Spring Security 6 (Stateless JWT + RBAC), Jakarta Servlet 6.0, JDBC (`PreparedStatement` + explicit ACID transactions), Spring Data JPA, H2/PostgreSQL.
- **Run**:
  ```bash
  cd backend/java-spring
  mvn spring-boot:run
  ```
- **Test**:
  ```bash
  mvn -f backend/java-spring/pom.xml test
  ```
- **Docs**: See [java-spring/README.md](./java-spring/README.md).

## 2. Node.js / Express API (`backend/node-express/`)
- **Stack**: Node.js, Express 4, TypeScript, Prisma ORM, Zod, JWT, BCrypt.
- **Run**:
  ```bash
  cd backend/node-express
  npm install
  npm run prisma:push
  npm run prisma:seed
  npm run dev
  ```
- **Test**:
  ```bash
  npm --prefix backend/node-express test
  ```

## Environment Variables
Copy `.env.example` to `.env` inside the respective service directory or export `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, and `DATABASE_URL` in your environment. Never commit `.env` files or production secrets.
