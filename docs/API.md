# NexBank REST API Documentation

## 1. Overview

NexBank exposes REST APIs for customer registration, authentication, account management, transaction processing, and administrative fraud investigation.

### Base URL

```text
http://localhost:8080
```

### API Format

- Request format: JSON
- Response format: JSON
- Authentication: JWT Bearer token
- Currency currently supported: INR

### Authentication Header

Protected endpoints require:

```http
Authorization: Bearer YOUR_ACCESS_TOKEN
```

The login endpoint returns an access token that must be supplied for subsequent authenticated requests.

## 2. Authentication and Registration

### 2.1 Register a Customer

**POST** `/api/users/register`

Authentication: Not required.

Request:

```json
{
  "name": "John Doe",
  "email": "john@example.com",
  "password": "ExamplePassword@2026",
  "phone": "+919876543210"
}
```

Validation:
- Name is required and limited to 100 characters.
- Email must be valid and limited to 254 characters.
- Password must contain between 12 and 72 characters.
- Phone number is optional and must follow the supported international number format.

Success response: `201 Created`

```json
{
  "id": 1,
  "name": "John Doe",
  "email": "john@example.com",
  "phone": "+919876543210",
  "createdAt": "2026-12-06T10:30:00"
}
```

### 2.2 Customer Login

**POST** `/api/auth/login`

Authentication: Not required.

Request:

```json
{
  "email": "john@example.com",
  "password": "ExamplePassword@2026"
}
```

Success response: `200 OK`

```json
{
  "accessToken": "JWT_ACCESS_TOKEN",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "userId": 1,
  "email": "john@example.com"
}
```

Use the returned access token in the Authorization header for protected endpoints.

### 2.3 Retrieve Authenticated Customer

**GET** `/api/auth/me`

Authentication: Customer JWT required.

Success response: `200 OK`

```json
{
  "userId": 1,
  "email": "john@example.com"
}
```

### 2.4 Verify Administrator Access

**GET** `/api/admin/me`

Authentication: Administrator JWT required.

Success response: `200 OK`

```json
{
  "message": "Admin access verified successfully",
  "email": "admin@example.com",
  "authorities": [
    "ROLE_ADMIN"
  ]
}
```

## 3. Account Management

All account endpoints require an authenticated customer JWT.

### 3.1 Open a Bank Account

**POST** `/api/accounts`

Request:

```json
{
  "accountType": "SAVINGS"
}
```

Success response: `201 Created`

The response includes an account representation and a `Location` header containing the newly created account resource URL.

Example response:

```json
{
  "id": 1,
  "accountNumber": "123456789012",
  "userId": 1,
  "accountType": "SAVINGS",
  "status": "ACTIVE",
  "balance": 0.00,
  "currency": "INR",
  "createdAt": "2026-12-06T10:35:00"
}
```

### 3.2 Retrieve Customer Accounts

**GET** `/api/accounts`

Success response: `200 OK`

Returns an array of accounts belonging to the authenticated customer.

```json
[
  {
    "id": 1,
    "accountNumber": "123456789012",
    "userId": 1,
    "accountType": "SAVINGS",
    "status": "ACTIVE",
    "balance": 5000.00,
    "currency": "INR",
    "createdAt": "2026-12-06T10:35:00"
  }
]
```

### 3.3 Retrieve a Specific Account

**GET** `/api/accounts/{accountNumber}`

Example:

```text
GET /api/accounts/123456789012
```

Success response: `200 OK`

Returns the requested account if it belongs to the authenticated customer.

## 4. Transaction Management

All transaction endpoints require an authenticated customer JWT.

Transaction requests also require an idempotency header.

### Idempotency Header

```http
Idempotency-Key: unique-request-key-123
```

The key must contain between 8 and 64 characters.

Reusing a key for the same request helps prevent duplicate transaction processing. Reusing it for a different request results in an idempotency conflict.

### 4.1 Deposit

**POST** `/api/transactions/deposits`

Headers:

```http
Authorization: Bearer YOUR_ACCESS_TOKEN
Idempotency-Key: deposit-request-001
Content-Type: application/json
```

Request:

```json
{
  "accountNumber": "123456789012",
  "amount": 5000.00,
  "description": "Initial deposit"
}
```

Success response: `200 OK`

```json
{
  "id": 1,
  "transactionReference": "TRANSACTION_REFERENCE",
  "transactionType": "DEPOSIT",
  "status": "COMPLETED",
  "amount": 5000.00,
  "currency": "INR",
  "sourceAccountNumber": null,
  "destinationAccountNumber": "123456789012",
  "description": "Initial deposit",
  "createdAt": "2026-12-06T10:40:00",
  "completedAt": "2026-12-06T10:40:01"
}
```

The source and destination account fields depend on the transaction type and may be null.

### 4.2 Withdrawal

**POST** `/api/transactions/withdrawals`

Headers:

```http
Authorization: Bearer YOUR_ACCESS_TOKEN
Idempotency-Key: withdrawal-request-001
Content-Type: application/json
```

Request:

```json
{
  "accountNumber": "123456789012",
  "amount": 1000.00,
  "description": "Cash withdrawal"
}
```

Success response: `200 OK`

Returns a TransactionResponse containing the transaction reference, type, status, amount, account information, and timestamps.

### 4.3 Transfer

**POST** `/api/transactions/transfers`

Headers:

```http
Authorization: Bearer YOUR_ACCESS_TOKEN
Idempotency-Key: transfer-request-001
Content-Type: application/json
```

Request:

```json
{
  "sourceAccountNumber": "123456789012",
  "destinationAccountNumber": "987654321098",
  "amount": 1500.00,
  "description": "Personal transfer"
}
```

Success response: `200 OK`

Returns a TransactionResponse.

Transaction validation includes:
- Both account numbers must contain exactly 12 digits.
- Source and destination accounts must be different.
- Amount must be greater than zero.
- Amount supports up to two decimal places.
- Both transfer accounts must use the supported currency.
- The authenticated customer must own the source account.

### 4.4 Retrieve Transaction History

**GET** `/api/transactions`

Authentication: Customer JWT required.

Success response: `200 OK`

Returns the authenticated customer's transaction history, newest first.

Example:

```json
[
  {
    "id": 1,
    "transactionReference": "TRANSACTION_REFERENCE",
    "transactionType": "TRANSFER",
    "status": "COMPLETED",
    "amount": 1500.00,
    "currency": "INR",
    "sourceAccountNumber": "123456789012",
    "destinationAccountNumber": "987654321098",
    "description": "Personal transfer",
    "createdAt": "2026-12-06T10:40:00",
    "completedAt": "2026-12-06T10:40:01"
  }
]
```

The endpoint retrieves records belonging to the authenticated initiating user.

## 5. Fraud Detection and Investigation

All fraud endpoints require administrator authorization.

Base path:

```text
/api/admin/fraud-alerts
```

### 5.1 Retrieve All Fraud Alerts

**GET** `/api/admin/fraud-alerts`

Success response: `200 OK`

Returns an array of FraudAlertResponse objects.

### 5.2 Retrieve an Individual Fraud Alert

**GET** `/api/admin/fraud-alerts/{alertId}`

Example:

```text
GET /api/admin/fraud-alerts/1
```

Success response: `200 OK`

Example:

```json
{
  "alertId": 1,
  "transactionId": 10,
  "transactionReference": "TRANSACTION_REFERENCE",
  "transactionType": "TRANSFER",
  "transactionStatus": "REVIEW_REQUIRED",
  "riskScore": 65,
  "riskLevel": "HIGH",
  "decision": "REVIEW",
  "alertStatus": "OPEN",
  "reasons": "Illustrative fraud detection reasons",
  "createdAt": "2026-12-06T10:45:00",
  "resolvedAt": null,
  "reviewNotes": null
}
```

### 5.3 Retrieve Investigation History

**GET** `/api/admin/fraud-alerts/{alertId}/history`

Example:

```text
GET /api/admin/fraud-alerts/1/history
```

Success response: `200 OK`

Returns an array of investigation events.

Example:

```json
[
  {
    "eventId": 1,
    "alertId": 1,
    "investigatorId": 2,
    "investigatorName": "Administrator",
    "investigatorEmail": "admin@example.com",
    "action": "REVIEW_STARTED",
    "notes": "Investigation started",
    "occurredAt": "2026-12-06T10:46:00"
  }
]
```

### 5.4 Start an Investigation

**POST** `/api/admin/fraud-alerts/{alertId}/start`

Example:

```text
POST /api/admin/fraud-alerts/1/start
```

Authentication: Administrator JWT required.

No request body is required.

Success response: `200 OK`

Returns the updated FraudAlertResponse.

### 5.5 Confirm Fraud

**POST** `/api/admin/fraud-alerts/{alertId}/confirm-fraud`

Request:

```json
{
  "notes": "The transaction was reviewed and confirmed as fraudulent."
}
```

Success response: `200 OK`

Returns the updated FraudAlertResponse.

### 5.6 Mark False Positive

**POST** `/api/admin/fraud-alerts/{alertId}/false-positive`

Request:

```json
{
  "notes": "The transaction was reviewed and determined to be legitimate."
}
```

Success response: `200 OK`

Returns the updated FraudAlertResponse.

This operation marks the alert as a false positive and executes the held transaction through the reviewed transaction execution workflow.

## 6. Response Data Structures

### AccountResponse

| Field | Type |
|---|---|
| id | Long |
| accountNumber | String |
| userId | Long |
| accountType | AccountType |
| status | AccountStatus |
| balance | BigDecimal |
| currency | String |
| createdAt | LocalDateTime |

### TransactionResponse

| Field | Type |
|---|---|
| id | Long |
| transactionReference | String |
| transactionType | TransactionType |
| status | TransactionStatus |
| amount | BigDecimal |
| currency | String |
| sourceAccountNumber | String / null |
| destinationAccountNumber | String / null |
| description | String / null |
| createdAt | LocalDateTime |
| completedAt | LocalDateTime / null |

### FraudAlertResponse

| Field | Type |
|---|---|
| alertId | Long |
| transactionId | Long |
| transactionReference | String |
| transactionType | TransactionType |
| transactionStatus | TransactionStatus |
| riskScore | Integer |
| riskLevel | FraudRiskLevel |
| decision | FraudDecision |
| alertStatus | FraudAlertStatus |
| reasons | String |
| createdAt | LocalDateTime |
| resolvedAt | LocalDateTime / null |
| reviewNotes | String / null |

### FraudInvestigationEventResponse

| Field | Type |
|---|---|
| eventId | Long |
| alertId | Long |
| investigatorId | Long |
| investigatorName | String |
| investigatorEmail | String |
| action | FraudInvestigationAction |
| notes | String |
| occurredAt | LocalDateTime |

## 7. Common HTTP Status Codes

| Status | Meaning |
|---|---|
| 200 | Request completed successfully |
| 201 | Resource created successfully |
| 400 | Invalid request or validation failure |
| 401 | Authentication required or invalid |
| 403 | Authenticated user does not have sufficient permissions |
| 404 | Requested resource not found |
| 409 | Conflict, such as an idempotency conflict |

The exact error status and message depend on the exception handling configured by the application.

The application's ApiError response model contains:

```json
{
  "timestamp": "2026-12-06T10:50:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Example validation error"
}
```

## 8. Postman Testing Guide

Recommended testing sequence:

1. Register a customer.
2. Log in and capture the JWT access token.
3. Retrieve the authenticated customer using `/api/auth/me`.
4. Open a savings account.
5. Retrieve customer accounts.
6. Perform a deposit.
7. Perform a withdrawal.
8. Transfer funds between accounts.
9. Retrieve transaction history.
10. Log in as an administrator.
11. Verify administrator access using `/api/admin/me`.
12. Retrieve fraud alerts.
13. Start an investigation.
14. Review investigation history.
15. Confirm fraud or mark a false positive.
16. Verify the resulting transaction and alert statuses.

Remember to use a new idempotency key for each distinct transaction request.

## 9. Notes and Limitations

- NexBank is a banking simulator, not a real banking application.
- The application currently uses an in-memory H2 database.
- Data is reset when the application restarts.
- Fraud scoring rules are illustrative.
- INR is the currently supported transaction currency.
- Administrative endpoints require administrator authorization.
- The API does not represent a production banking or payment integration.

---

**Project:** NexBank — Smart Banking & Fraud Detection Simulator
**Repository:** https://github.com/Brijesh0987/NexBank
**Backend:** Java 21 and Spring Boot