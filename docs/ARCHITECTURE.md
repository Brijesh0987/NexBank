# NexBank — Backend Architecture

## 1. Overview

NexBank follows a layered backend architecture built using Java 21 and Spring Boot.

The application separates HTTP request handling, business logic, persistence, authentication, and domain models into dedicated components.

The main backend responsibilities are:

- User authentication and authorization.
- Customer bank account management.
- Transaction processing.
- Double-entry ledger accounting.
- Fraud detection and investigation.
- Transaction history retrieval.

## 2. High-Level Architecture

```text
                 Client Applications
                         |
                         v
                 REST Controllers
                         |
                         v
                  Service Layer
                         |
          +--------------+---------------+
          |              |               |
          v              v               v
     Authentication  Transaction     Fraud Detection
       and Security    Processing    and Investigation
          |              |               |
          +--------------+---------------+
                         |
                         v
                 Repository Layer
                         |
                         v
                   H2 Database
```

## 3. Package Responsibilities

The main application package is:

`com.nexbank`

| Package | Responsibility |
|---|---|
| config | Application and security configuration |
| controller | REST API request handling |
| dto | Request and response data objects |
| entity | Domain entities and database models |
| exception | Application-specific exceptions |
| repository | Database access using Spring Data JPA |
| security | Authentication and JWT-related components |
| service | Business logic and transaction processing |

## 4. Authentication and Authorization

NexBank uses Spring Security and JWT-based authentication.

The authentication workflow is:

1. A customer registers using the registration API.
2. The submitted password is hashed using BCrypt.
3. The customer authenticates using the login API.
4. The application validates the credentials.
5. A JWT access token is generated.
6. Protected API requests include the token in the Authorization header.

The application supports two roles:

- `ROLE_CUSTOMER`
- `ROLE_ADMIN`

Customer operations are authenticated, while administrative endpoints require administrator authorization.

Role-based authorization is enforced on the server using Spring Security.

## 5. Account Management

The account management module supports:

- Creating savings and current accounts.
- Retrieving customer-owned accounts.
- Managing account balances.
- Account status management.
- Validating ownership before customer operations.

Account balances use `BigDecimal` to avoid floating-point arithmetic problems in monetary calculations.

The development application currently uses INR as its supported transaction currency.

## 6. Transaction Processing Architecture

The transaction engine supports three main operations:

- Deposits
- Withdrawals
- Transfers

The `TransactionService` coordinates transaction execution.

### Transaction Processing Flow

```text
Incoming Transaction Request
             |
             v
     Request Validation
             |
             v
    Idempotency Validation
             |
             v
       Lock Required Data
             |
             v
    Create Transaction Record
             |
             v
      Fraud Risk Analysis
             |
       +-----+------+
       |            |
       v            v
      ALLOW       REVIEW / BLOCK
       |            |
       v            v
 Update Balances   Hold or Block
       |
       v
 Create Ledger Entries
       |
       v
 Mark Transaction Completed
```

Transactions requiring review or blocking do not move account balances before the relevant decision is resolved.

### Transaction Idempotency

Each transaction request uses an idempotency key.

The application stores the key along with a request hash to help prevent duplicate processing.

Reusing an idempotency key with a different transaction request results in an idempotency conflict.

### Transaction Consistency

The transaction engine uses:

- Spring-managed database transactions.
- Pessimistic account locking.
- Consistent account lock ordering for transfers.
- Request validation.
- Account ownership checks.
- Transaction state validation.

These mechanisms help maintain consistent account balances during transaction processing.

## 7. Double-Entry Ledger Accounting

NexBank maintains ledger records for completed transactions.

Each completed transaction generates corresponding debit and credit entries of equal value.

### Deposit

- Debit: Cash clearing ledger account.
- Credit: Customer deposit liability ledger account.

### Withdrawal

- Debit: Customer deposit liability ledger account.
- Credit: Cash clearing ledger account.

### Transfer

- Debit: Sender's customer ledger account.
- Credit: Recipient's customer ledger account.

The debit and credit entries are associated with their corresponding bank transaction.

This design demonstrates double-entry accounting principles within the simulator.

## 8. Fraud Detection Architecture

The fraud detection module evaluates transaction characteristics and calculates a risk score.

The implemented illustrative rules consider factors such as:

- Transaction amount.
- Recent transaction activity.
- First-time recipient transfers.

The resulting score determines a risk level and decision.

| Risk Level | Score |
|---|---:|
| LOW | Below 30 |
| MEDIUM | 30–59 |
| HIGH | 60–79 |
| CRITICAL | 80–100 |

The configured decisions are:

| Decision | Behaviour |
|---|---|
| ALLOW | Transaction continues |
| REVIEW | Transaction is held for investigation |
| BLOCK | Transaction is blocked |

These rules are demonstrative and are not production banking fraud standards.

## 9. Fraud Investigation Workflow

Administrative users can investigate fraud alerts.

The investigation workflow supports:

1. Retrieving fraud alerts.
2. Viewing alert details.
3. Starting an investigation.
4. Confirming suspected fraud.
5. Marking an alert as a false positive.
6. Reviewing investigation event history.

Transactions held for review can be executed after an authorized false-positive decision.

The investigation workflow records the investigator, action, notes, and timestamp.

## 10. Database and Persistence

NexBank uses Spring Data JPA and an H2 in-memory database for development.

Core persistence entities include:

- User
- Account
- BankTransaction
- LedgerAccount
- LedgerEntry
- FraudAlert
- FraudInvestigationEvent

The current H2 in-memory configuration resets stored data when the application restarts.

Persistent production database deployment is outside the current development configuration.

## 11. Testing Strategy

The project uses:

- JUnit 5
- Mockito
- Spring Boot testing support

Testing covers important application functionality, including:

- Authentication and authorization.
- Account operations.
- Deposit, withdrawal, and transfer processing.
- Idempotency.
- Ledger entry creation.
- Fraud risk decisions.
- Administrative investigation workflows.
- Reviewed transaction execution.

Run the automated test suite using:

```powershell
.\mvnw.cmd clean test
```

## 12. Security Considerations

The project implements:

- BCrypt password hashing.
- JWT-based authentication.
- Role-based access control.
- Server-side endpoint authorization.
- Customer account ownership validation.
- Environment-based secret configuration.

The application is a development and demonstration project, not a production banking system.

Production deployment would require additional security reviews, persistent infrastructure, monitoring, operational controls, and broader security testing.

## 13. Future Improvements

Potential future improvements include:

- Persistent database integration.
- Expanded concurrency and rollback testing.
- Additional fraud detection rules.
- More comprehensive API integration tests.
- Production-grade token handling.
- Monitoring and audit observability.
- Completion of customer and administrator dashboards.

---

**Project:** NexBank — Smart Banking & Fraud Detection Simulator
**Backend Stack:** Java 21, Spring Boot, Spring Security, Spring Data JPA, H2
**Repository:** https://github.com/Brijesh0987/NexBank