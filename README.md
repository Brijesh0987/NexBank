# NexBank — Smart Banking & Fraud Detection Simulator

NexBank is a Java-based banking simulator built with Spring Boot. It demonstrates secure customer authentication, bank account management, transaction processing, double-entry ledger accounting, and fraud detection with an administrative investigation workflow.

> **Project type:** Portfolio / Learning Project
> **Current review scope:** Backend implementation
> **Status:** Backend features implemented; frontend development is ongoing.

NexBank is a simulation project. It is not connected to real banks, payment networks, or financial institutions and must not be used to process real money.

---

## Key Features

### Authentication and Authorization
- Customer registration and login.
- Password hashing using BCrypt.
- JWT-based authentication.
- Role-based access control for customers and administrators.
- Protected administrative endpoints.

### Account Management
- Customer bank account creation.
- Savings and current account types.
- Account balance and account status management.
- Ownership validation for customer operations.

### Transaction Processing
- Deposits, withdrawals, and account-to-account transfers.
- Transaction idempotency using request keys.
- Atomic transaction processing.
- Account locking to help protect concurrent balance updates.
- Double-entry ledger records for completed transactions.
- Customer-specific transaction history.

### Fraud Detection and Investigation
- Rule-based transaction risk scoring.
- Risk levels and ALLOW, REVIEW, and BLOCK decisions.
- Fraud alert generation.
- Administrative investigation workflow.
- Investigation history and action auditing.
- Held transactions can be reviewed before execution.

The fraud detection rules are illustrative and are not a substitute for real-world banking fraud controls.

---

## Technology Stack

| Technology | Purpose |
|---|---|
| Java 21 | Programming language |
| Spring Boot 4.2.0 | Application framework |
| Spring Web MVC | REST APIs |
| Spring Data JPA | Persistence layer |
| Spring Security | Application security |
| OAuth2 Resource Server / JWT | Token authentication |
| BCrypt | Password hashing |
| H2 Database | Development database |
| Maven | Build and dependency management |
| JUnit 5 / Mockito | Automated testing |

---

## Application Architecture

The backend follows a layered architecture:

```text
Client
  |
  v
REST Controllers
  |
  v
Service Layer
  |
  +---- Authentication and Authorization
  |
  +---- Account Management
  |
  +---- Transaction Processing
  |
  +---- Fraud Detection and Investigation
  |
  v
Spring Data JPA Repositories
  |
  v
H2 Database
```

### Main Package Structure

```text
src/main/java/com/nexbank/
├── config/
├── controller/
├── dto/
├── entity/
├── exception/
├── repository/
├── security/
└── service/
```

- **config:** Application and security configuration.
- **controller:** REST API endpoints.
- **dto:** API request and response objects.
- **entity:** Database entities and domain models.
- **exception:** Application-specific exception handling.
- **repository:** Database access interfaces.
- **security:** JWT and authentication components.
- **service:** Business logic and transaction processing.

---

## Transaction and Ledger Design

NexBank uses a double-entry ledger approach for completed financial transactions.

Each completed transaction generates corresponding debit and credit ledger entries of equal value.

For example, an approved transfer records:
- A debit against the sender's customer ledger account.
- A credit against the recipient's customer ledger account.

Transaction processing also uses database transactions, account locking, and idempotency checks to help maintain consistency and prevent duplicate processing.

Transactions requiring fraud review or blocking do not move account balances before the relevant decision is resolved.

---

## Fraud Detection Workflow

The fraud detection service evaluates transaction characteristics and produces a risk score.

Depending on the configured rules, the transaction receives one of these decisions:

| Decision | Behaviour |
|---|---|
| ALLOW | Continue transaction processing |
| REVIEW | Hold the transaction for administrative investigation |
| BLOCK | Prevent the transaction from executing |

Administrators can investigate alerts, record their decisions, and review the associated investigation history.

These rules are demonstrative and are not production-grade fraud detection standards.

---

## API Overview

Base URL for local development:

```text
http://localhost:8080
```

### Authentication and Registration

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/users/register` | Register a customer |
| POST | `/api/auth/login` | Authenticate a user |
| GET | `/api/auth/me` | Retrieve authenticated customer details |
| GET | `/api/admin/me` | Verify administrator access |

### Account Management

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/accounts` | Create a bank account |
| GET | `/api/accounts` | Retrieve customer accounts |
| GET | `/api/accounts/{accountNumber}` | Retrieve a specific customer account |

### Transaction Management

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/transactions` | Retrieve customer transaction history |
| POST | `/api/transactions/deposits` | Deposit funds |
| POST | `/api/transactions/withdrawals` | Withdraw funds |
| POST | `/api/transactions/transfers` | Transfer funds |

Transaction creation endpoints require an `Idempotency-Key` request header.

### Fraud Detection and Investigation

All endpoints below require administrator authorization.

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/admin/fraud-alerts` | Retrieve fraud alerts |
| GET | `/api/admin/fraud-alerts/{alertId}` | Retrieve an individual fraud alert |
| GET | `/api/admin/fraud-alerts/{alertId}/history` | Retrieve investigation history |
| POST | `/api/admin/fraud-alerts/{alertId}/start` | Start an investigation |
| POST | `/api/admin/fraud-alerts/{alertId}/confirm-fraud` | Confirm a fraudulent transaction |
| POST | `/api/admin/fraud-alerts/{alertId}/false-positive` | Mark an alert as a false positive |

Authenticated API requests require a valid Bearer JWT. Administrative endpoints require administrator authorization.

For request and response examples, validation rules, and Postman instructions, see [docs/API.md](docs/API.md).

---

## Prerequisites

Install the following before running the application:

- JDK 21
- Git
- IntelliJ IDEA (recommended)

Maven does not need to be installed separately because the Maven Wrapper is included.

---

## Configuration

The application uses environment variables for sensitive configuration.

| Environment variable | Purpose |
|---|---|
| `NEXBANK_JWT_SECRET` | Secret used for JWT signing and validation |
| `NEXBANK_ADMIN_EMAIL` | Email used to initialize the administrator |
| `NEXBANK_ADMIN_PASSWORD` | Password used to initialize the administrator |

An example configuration template is provided in `.env.example`.

Configure these variables through your IDE's Run Configuration or your local environment.

Use a strong, private JWT secret and a secure local administrator password. Never commit real secrets, passwords, access tokens, or private credentials to the repository.

---

## Getting Started

### 1. Clone the repository

```bash
git clone https://github.com/Brijesh0987/NexBank.git
cd NexBank
```

### 2. Configure environment variables

Set the required environment variables locally before starting the application.

### 3. Run automated tests

**Windows PowerShell:**

```powershell
.\mvnw.cmd clean test
```

**macOS / Linux:**

```bash
./mvnw clean test
```

### 4. Start the application

**Windows PowerShell:**

```powershell
.\mvnw.cmd spring-boot:run
```

**macOS / Linux:**

```bash
./mvnw spring-boot:run
```

The application runs locally on port `8080`, unless configured otherwise.

---

## Database

The current development configuration uses an in-memory H2 database.

This is convenient for local testing, but data is not retained after the application restarts. A persistent production database is outside the current project scope.

---

## Security Notes

- Passwords are stored using BCrypt hashing.
- API authentication uses JWT.
- Customer and administrator access is separated using roles.
- Customer operations validate account ownership.
- Administrative operations are protected by server-side authorization.
- Secrets are supplied through environment variables.
- Sensitive local configuration files are excluded through `.gitignore`.

This project is intended for demonstration and review, not production deployment.

---

## Documentation

Additional technical documentation is available in the `docs/` directory:

- [Backend Architecture](docs/ARCHITECTURE.md)
- [REST API Reference](docs/API.md)

---

## Current Development Status

**Backend:** Core authentication, account management, transaction processing, ledger accounting, fraud detection, and investigation workflow have been implemented.

**Frontend:** Customer and administrator dashboard development is ongoing.

**Testing:** Automated tests are maintained with the Maven test suite.

---

## Repository

GitHub: https://github.com/Brijesh0987/NexBank

---

*Built as a software engineering portfolio project to demonstrate backend development, application security, transaction consistency, and fraud detection workflows.*