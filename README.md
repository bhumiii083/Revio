# Revio

**Revio** is a Spring Boot-based collaborative code review platform organized as a set of microservices. The repository contains an API Gateway, authentication service, Eureka service-discovery server, and review service.

## Overview

Revio models a code-review workflow where a developer creates a submission containing project/repository information, a reviewer reviews the submission and records a decision, comments can be attached to reviews, and system actions can be recorded through audit logs.

The current project focuses on the backend/service layer. A frontend application is not included in the repository.

---

## Architecture

```text
                         ┌──────────────────────┐
                         │     API Gateway      │
                         │        :9000         │
                         └──────────┬───────────┘
                                    │
                                    ▼
                         ┌──────────────────────┐
                         │  Eureka Discovery    │
                         │        :8761         │
                         └───────┬───────┬──────┘
                                 │       │
                    ┌────────────▼─┐   ┌─▼──────────────┐
                    │ Auth Service │   │ Review Service │
                    │    :9004     │   │    :9005       │
                    └───────┬──────┘   └──────┬─────────┘
                            │                 │
                            ▼                 ▼
                         MySQL             MySQL
```

### Services

| Service | Responsibility | Port |
|---|---|---:|
| `revio-api-gateway` | Entry point for API traffic and gateway routing | 9000 |
| `revio-discovery-server` | Eureka service registry and discovery | 8761 |
| `revio-auth-service` | User registration, login, roles and JWT authentication | 9004 |
| `revio-review-service` | Submissions, reviews, comments and audit logs | 9005 |

---

## Technology Stack

- **Java**
- **Spring Boot**
- **Spring Security**
- **Spring Data JPA / Hibernate**
- **Spring Cloud Gateway**
- **Netflix Eureka**
- **JWT**
- **MySQL**
- **Maven**
- **OpenAPI / Swagger**
- **Resilience4j**
- **Docker**

---

## Repository Structure

```text
Revio/
├── revio-api-gateway/
│   ├── src/
│   └── pom.xml
│
├── revio-auth-service/
│   ├── src/
│   │   └── main/
│   │       ├── java/com/revio/
│   │       │   ├── controller/
│   │       │   ├── dto/
│   │       │   ├── entity/
│   │       │   ├── exception/
│   │       │   ├── mapper/
│   │       │   ├── repo/
│   │       │   ├── security/
│   │       │   └── service/
│   │       └── resources/
│   └── pom.xml
│
├── revio-discovery-server/
│   ├── src/
│   └── pom.xml
│
├── revio-review-service/
│   ├── src/
│   │   └── main/
│   │       ├── java/com/revio/
│   │       │   ├── controller/
│   │       │   ├── dto/
│   │       │   ├── entity/
│   │       │   ├── exception/
│   │       │   ├── repo/
│   │       │   ├── security/
│   │       │   └── service/
│   │       └── resources/
│   └── pom.xml
│
└── .gitignore
```

---

# Authentication & Authorization

The authentication service provides user registration and login functionality and uses Spring Security with JWT-based authentication.

## Registration

```http
POST /auth/register
```

A registration request is converted into a `User` entity.

The service:

1. Checks whether the email already exists.
2. Hashes the password using `BCryptPasswordEncoder`.
3. Assigns the requested role.
4. Saves the user using the repository layer.

## Login

```http
POST /auth/login
```

The login process:

1. Finds the user using their email.
2. Verifies the supplied password against the stored BCrypt hash.
3. Generates a JWT after successful authentication.

The generated JWT contains information including:

- User email
- User role
- User ID
- Issue time
- Expiration time

The token is signed using the configured JWT secret.

## Security Configuration

The authentication service uses stateless Spring Security.

The JWT authentication filter is placed before Spring Security's `UsernamePasswordAuthenticationFilter`.

The configured authorization rules include:

| Endpoint | Access |
|---|---|
| `/auth/**` | Public |
| `/swagger-ui/**` | Public |
| `/v3/api-docs/**` | Public |
| `/users/**` | ADMIN |
| `/developer/**` | DEVELOPER |
| `/reviewer/**` | REVIEWER |
| Other endpoints | Authenticated users |

---

# User Roles

The authentication service models three primary roles:

```text
ADMIN
DEVELOPER
REVIEWER
```

These roles are used for role-based access control through Spring Security.

The repository also contains role-specific developer and reviewer controller classes.

> **Current implementation note:** The `DeveloperController` and `ReviewerController` in the authentication service currently contain placeholder/TODO endpoints. The implemented submission and review functionality currently resides in `revio-review-service`.

---

# Review Workflow

The review service contains four main functional areas:

1. Submissions
2. Reviews
3. Review comments
4. Audit logs

## 1. Create a Submission

```http
POST /submissions
```

A submission contains information such as:

- Title
- Description
- GitHub URL
- Branch name

New submissions are initially assigned the status:

```text
PENDING
```

A corresponding audit-log entry is also created for the submission action.

## 2. View Submissions

### Get submissions for a developer

```http
GET /submissions/my
```

Returns submissions associated with the specified developer.

### Get a submission by ID

```http
GET /submissions/{id}
```

Returns a submission using its ID.

---

# Review Management

## Create a Review

```http
POST /reviews/{submissionId}
```

A review is associated with a submission and stores information including:

- Submission ID
- Reviewer ID
- Reviewer email
- Review decision
- Review timestamp

The review decision is represented using the `ReviewDecision` enum.

When a review is created, the submission status is updated according to the decision:

```text
APPROVED → APPROVED

Other decision → REJECTED
```

An audit-log entry is also created for the review action.

## Get Reviews

```http
GET /reviews/{submissionId}
```

Returns the reviews associated with a submission.

---

# Review Comments

Comments can be attached to individual reviews.

## Add a Comment

```http
POST /comments/{reviewId}
```

Adds a comment to a review.

## Get Comments

```http
GET /comments/{reviewId}
```

Returns comments associated with a review.

The review service represents comments using the `ReviewComment` entity.

---

# Audit Logs

The review service provides endpoints for audit-log operations.

## Create an Audit Log

```http
POST /admin/logs
```

Creates an audit-log entry using an action and the person responsible for the action.

## Get Audit Logs

```http
GET /admin/logs
```

Returns available audit-log records.

An audit log records:

- ID
- Action
- Performed-by value
- Timestamp

---

# Domain Model

The core domain relationships can be represented as:

```text
Submission
    │
    ├── Review
    │      │
    │      └── ReviewComment
    │
    └── SubmissionStatus

Review
    └── ReviewDecision

AuditLog
    └── Records system actions
```

## Submission Status

Submissions use the `SubmissionStatus` enum.

The current workflow moves submissions through:

```text
PENDING
   │
   ├── APPROVED
   │
   └── REJECTED
```

## Review Decisions

Review decisions are represented by the `ReviewDecision` enum.

## Issue Types

The review service also contains an `IssueType` enum for categorizing review issues.

---

# Data Access Layer

The project uses Spring Data repositories for persistence.

### Review Service

Repositories are provided for:

- `Submission`
- `Review`
- `ReviewComment`
- `AuditLog`

### Authentication Service

The authentication service provides repository access for:

- `User`

The service layer sits between controllers and repositories and contains the application-level operations and DTO mapping.

---

# DTO-Based API Design

The project separates API request/response objects from persistence entities.

Examples include:

### Authentication

```text
LoginRequest
LoginResponse
RegisterRequest
UserResponse
```

### Submissions

```text
CreateSubmissionRequest
SubmissionResponse
```

### Reviews

```text
CreateReviewRequest
ReviewResponse
```

### Comments

```text
CreateReviewCommentRequest
ReviewCommentResponse
```

### Audit Logs

```text
AuditLogResponse
```

Separating DTOs from JPA entities keeps the REST API models independent from the persistence layer.

---

# Exception Handling

The services contain custom exceptions and global exception-handling components.

Examples include handling for:

- User not found
- Invalid credentials
- Duplicate email
- Submission not found
- Review not found

This allows application errors to be handled separately from the main business logic.

---

# API Documentation

The authentication and review services include OpenAPI/Swagger support.

Swagger/OpenAPI endpoints are permitted through the security configuration:

```text
/swagger-ui/**
/v3/api-docs/**
```

After starting the relevant service, Swagger UI can be accessed through that service's configured port.

---

# Running the Project

## Prerequisites

Install the following:

- Java JDK
- MySQL

Maven is also supported through the Maven Wrapper included in the service directories.

## 1. Clone the Repository

```bash
git clone https://github.com/bhumiii083/Revio.git
cd Revio
```

## 2. Configure MySQL

Create the required databases for the authentication and review services.

Update the corresponding `application.properties` files with your local database configuration.

**Do not commit real database credentials or JWT secrets to the repository.**

For example, configuration should use environment-specific values rather than hardcoded secrets.

## 3. Start the Discovery Server

Start:

```text
revio-discovery-server
```

The Eureka discovery server runs on:

```text
http://localhost:8761
```

## 4. Start the Authentication Service

Start:

```text
revio-auth-service
```

The authentication service runs on:

```text
http://localhost:9004
```

## 5. Start the Review Service

Start:

```text
revio-review-service
```

The review service runs on:

```text
http://localhost:9005
```

## 6. Start the API Gateway

Start:

```text
revio-api-gateway
```

The API Gateway runs on:

```text
http://localhost:9000
```

The intended architecture exposes application traffic through the gateway while the individual services register with Eureka.

---

# Building the Services

From an individual service directory:

```bash
./mvnw clean install
```

On Windows:

```bash
mvnw.cmd clean install
```

To run a Spring Boot service directly:

```bash
./mvnw spring-boot:run
```

---

# API Reference

## Authentication Service

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/auth/register` | Register a user |
| POST | `/auth/login` | Authenticate and receive a JWT |

## Review Service

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/submissions` | Create a submission |
| GET | `/submissions/my` | Get submissions for a developer |
| GET | `/submissions/{id}` | Get a submission |
| POST | `/reviews/{submissionId}` | Create a review |
| GET | `/reviews/{submissionId}` | Get reviews for a submission |
| POST | `/comments/{reviewId}` | Add a review comment |
| GET | `/comments/{reviewId}` | Get review comments |
| POST | `/admin/logs` | Create an audit-log entry |
| GET | `/admin/logs` | Get audit logs |

---

# Current Implementation Status

Revio is currently a backend-focused microservices project.

Implemented areas include:

- User registration
- Password hashing using BCrypt
- JWT generation and validation
- Role-aware Spring Security configuration
- User persistence using JPA
- Submission creation and retrieval
- Review creation and retrieval
- Submission status updates based on review decisions
- Review comments
- Audit-log persistence and retrieval
- Eureka-based service discovery
- API Gateway
- OpenAPI/Swagger support

Some role-specific controllers in the authentication service are currently scaffolding/placeholder endpoints and contain TODOs for integration with the review service.

The review-service controllers also currently contain development-time hardcoded developer/reviewer identity values when creating submissions and reviews. These should be replaced with the authenticated user's identity from JWT claims before treating the system as production-ready.

---

# Future Improvements

Potential improvements based on the current implementation include:

- Replace hardcoded developer/reviewer IDs and emails with authenticated JWT claims.
- Fully connect the role-specific developer/reviewer controllers to the review service.
- Add service-to-service authentication.
- Add comprehensive automated tests for controllers, services, security and repositories.
- Add Docker Compose orchestration for the complete microservice stack and MySQL instances.
- Move database credentials and JWT secrets to environment variables or a secrets manager.
- Add CI/CD for automated build and test execution.
- Add a frontend client for developer and reviewer workflows.
- Expand review-issue tracking using the existing issue-type model.
- Improve audit logging so business operations automatically create consistent audit events.

---

# Security Notes

Configuration files should never contain real database credentials, JWT signing secrets, or other sensitive values in a public repository.

For local development, provide secrets through environment-specific configuration or environment variables and keep those values out of version control.

If credentials or signing secrets have previously been committed to a public repository, they should be rotated.

---

# Project Goals

Revio was built to explore:

- Spring Boot microservices
- REST API design
- Service discovery
- API Gateway architecture
- JWT-based authentication
- Role-based authorization
- Relational persistence with JPA/MySQL
- Layered application architecture
- DTO/entity separation
- Code-review workflow modeling
- Audit logging
