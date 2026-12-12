# Manufacturing ERP Backend (Spring Boot 3 + PostgreSQL)

A modular, transactional Manufacturing ERP backend designed to power a modern React or Next.js frontend. It implements end-to-end manufacturing operations with strict inventory integrity, multi-warehouse tracking, versioned Bills of Materials (BOM), stock reservations, immutable stock transaction ledgers, and JWT role-based security.

## End-to-End Business Workflow

```text
Supplier
   ↓
Purchase Order (DRAFT → PENDING → APPROVED)
   ↓
Goods Receiving (GRN, full or partial, idempotent)
   ↓
Raw Material Inventory (per warehouse + PURCHASE_IN stock ledger)
   ↓
Bill of Materials (Versioned BOM + wastage calculation)
   ↓
Production Order (DRAFT → PLANNED → APPROVED → IN_PROGRESS → COMPLETED)
   ↓
Raw Material Issuance & Actual Consumption (PRODUCTION_OUT stock ledger)
   ↓
Finished Goods Inventory (Accepted qty only, PRODUCTION_IN stock ledger)
   ↓
Sales Order (DRAFT → CONFIRMED with atomic stock reservation)
   ↓
Product Delivery (Full or partial, SALES_OUT stock ledger)
   ↓
Dashboard KPIs & Analytical Reports
```

---

## Technology Stack

- **Java**: 17+ (configured as `17` in `pom.xml` to match local JDK 17; fully compatible with Java 21 by setting `<java.version>21</java.version>`)
- **Framework**: Spring Boot 3.4.5
- **Build Tool**: Maven Wrapper (`./mvnw` / `mvnw.cmd`)
- **Persistence**: Spring Data JPA / Hibernate (`ddl-auto: validate`)
- **Database**: PostgreSQL 15+ (`manufacturing_erp`)
- **Migrations**: Flyway (`V1__init_schema.sql`, `V2__seed_master_data.sql`)
- **Security**: Spring Security 6, Stateless JWT (`jjwt 0.12.6`), Token Versioning Logout, BCrypt (strength 12)
- **Validation**: Jakarta Bean Validation + Service-layer Business Rules
- **API Documentation**: Springdoc OpenAPI 3 / Swagger UI with JWT Bearer authorization
- **Utilities**: Lombok

---

## Prerequisites & Database Setup

1. **PostgreSQL 15+** running on `localhost:5432` (or a cloud PostgreSQL instance such as Neon, Aiven, Supabase, or Render PostgreSQL).
2. Create the database:

```sql
CREATE DATABASE manufacturing_erp;
```

3. Flyway automatically executes all schema and seed migrations on startup:
   - `src/main/resources/db/migration/V1__init_schema.sql` — Normalized PostgreSQL schema, foreign keys, unique constraints, indexes, and non-negative inventory checks.
   - `src/main/resources/db/migration/V2__seed_master_data.sql` — Seeds the 6 roles (`ADMIN`, `MANAGER`, `SALES`, `PRODUCTION`, `WAREHOUSE`, `QA`), standard units, electronics catalog, BOMs, opening stock, and the development Admin account.

---

## Configuration

- [application.properties](file:///c:/Users/Nitin/Documents/ERP_Project/src/main/resources/application.properties) — Spring Boot configuration (externalized via environment variables)

| Environment Variable | Description | Default |
|---|---|---|
| `SERVER_PORT` | HTTP server port | `8080` |
| `DB_URL` | PostgreSQL JDBC connection URL | `jdbc:postgresql://localhost:5432/manufacturing_erp` |
| `DB_USERNAME` | PostgreSQL username | `postgres` |
| `DB_PASSWORD` | PostgreSQL password | `postgres` |
| `JWT_SECRET` | HMAC-SHA256 signing secret (min 32 chars) | *(required in prod)* |
| `JWT_EXPIRATION_MS` | JWT access token TTL in milliseconds | `86400000` (24h) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins | `http://localhost:3000,http://localhost:5173` |
| `PASSWORD_RESET_EXPIRATION_MINUTES` | Reset token validity | `30` |
| `EXPOSE_RESET_TOKEN_DEV` | Return reset token in API response (dev only) | `false` |

### Running Locally (PowerShell)

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/manufacturing_erp"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="your_postgres_password"
$env:JWT_SECRET="replace-with-a-strong-256-bit-minimum-secret-key-for-manufacturing-erp-jwt-signing"
$env:EXPOSE_RESET_TOKEN_DEV="true"

.\mvnw.cmd spring-boot:run
```

Or build and run the JAR:

```powershell
.\mvnw.cmd clean package -DskipTests
java -jar target/ERP_Project-1.0.0.jar
```

---

## Sample Development Login Credentials

Seeded by Flyway `V2__seed_initial_data.sql` for local development only (**change immediately in production**):

- **Username**: `admin`
- **Email**: `admin@manufacturing-erp.local`
- **Password**: `Admin@123`
- **Role**: `ADMIN`

Additional users with `MANAGER`, `SALES`, `PRODUCTION`, or `WAREHOUSE` roles can be created by an `ADMIN` via `POST /api/v1/auth/register`.

---

## Swagger / OpenAPI & Postman

- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`
- Click **Authorize** in Swagger UI and paste your JWT token obtained from `POST /api/v1/auth/login` (without the `Bearer ` prefix — Swagger adds it automatically).
- **Postman Collection**: Import `postman/manufacturing_erp_postman_collection.json` for ready-to-run requests covering the full ERP lifecycle.

---

## Roles & Permission Matrix

| Module / Capability | ADMIN | MANAGER | SALES | PRODUCTION | WAREHOUSE |
|---|:---:|:---:|:---:|:---:|:---:|
| User & Role Management (`/users`, `/roles`, `/auth/register`) | Full | - | - | - | - |
| Categories, Units, Products (Read / Write) | R / W | R / W | R | R | R |
| Customers (Read / Write) | R / W | R / W | R / W | - | - |
| Suppliers (Read / Write) | R / W | R / W | - | - | R |
| Employees (Read / Write) | R / W | R | - | - | - |
| Warehouses (Read / Write) | R / W | R / W | R | R | R / W |
| Inventory View / Adjustments & Transfers | R / W | R / W | R | R | R / W |
| Stock Transaction Ledger (Immutable Read) | R | R | - | R | R |
| BOM (Create/Update / Activate-Deactivate) | Full | Full | - | R / Draft | R |
| Purchase Orders (Create/Update / Approve / Receive) | Full | Full | - | - | Create / Receive |
| Sales Orders (Create/Confirm/Cancel / Deliver) | Full | Full | Full | - | R / Deliver |
| Production Orders (Create/Plan/Start/Consume/Complete / Approve) | Full | Full | - | Execution | R / Issue Materials |
| Dashboard Summary | R | R | R | R | R |
| Analytical Reports | Full | Full | Sales/Stock | Prod/Stock | Stock/Ledger |

---

## API Endpoint Breakdown (`/api/v1`)

### Authentication & Users
- `POST /api/v1/auth/login` — Authenticate and receive JWT
- `POST /api/v1/auth/register` — Register user (ADMIN)
- `POST /api/v1/auth/logout` — Revoke all active tokens via token versioning
- `GET /api/v1/auth/me` — Get current user profile
- `POST /api/v1/auth/change-password` — Change password and rotate token version
- `POST /api/v1/auth/forgot-password` — Generate time-limited reset token
- `POST /api/v1/auth/reset-password` — Reset password using valid token
- `GET/PUT/DELETE /api/v1/users`, `GET /api/v1/roles`

### Master Data
- `GET/POST/PUT/DELETE /api/v1/categories`
- `GET/POST/PUT/DELETE /api/v1/units`
- `GET/POST/PUT/DELETE /api/v1/products`
- `GET/POST/PUT/DELETE /api/v1/customers`
- `GET/POST/PUT/DELETE /api/v1/suppliers`
- `GET/POST/PUT/DELETE /api/v1/employees`
- `GET/POST/PUT/DELETE /api/v1/warehouses`

### Inventory & Immutable Stock Ledger
- `GET /api/v1/inventory` — Paginated multi-warehouse stock
- `GET /api/v1/inventory/product/{productId}` — Product stock across warehouses
- `GET /api/v1/inventory/low-stock` — Active products below minimum threshold
- `POST /api/v1/inventory/adjustments` — Atomic stock adjustment + ledger entry
- `POST /api/v1/inventory/transfers` — Deadlock-safe warehouse-to-warehouse transfer
- `GET /api/v1/inventory/transactions` — Immutable stock transaction history

### Bill of Materials (BOM)
- `GET/POST /api/v1/boms`
- `GET/PUT /api/v1/boms/{id}`
- `GET /api/v1/boms/product/{finishedProductId}/active`
- `POST /api/v1/boms/{id}/activate`
- `POST /api/v1/boms/{id}/deactivate`
- `GET /api/v1/boms/{id}/calculate-requirements?quantity=10`

### Purchase Management
- `GET/POST /api/v1/purchases`
- `GET/PUT /api/v1/purchases/{id}`
- `POST /api/v1/purchases/{id}/submit`
- `POST /api/v1/purchases/{id}/approve`
- `POST /api/v1/purchases/{id}/receive`
- `POST /api/v1/purchases/{id}/cancel`
- `GET /api/v1/purchases/{id}/receipts`

### Sales Management
- `GET/POST /api/v1/sales`
- `GET/PUT /api/v1/sales/{id}`
- `POST /api/v1/sales/{id}/confirm`
- `POST /api/v1/sales/{id}/deliver`
- `POST /api/v1/sales/{id}/cancel`
- `GET /api/v1/sales/{id}/deliveries`

### Production Management
- `GET/POST /api/v1/production`
- `GET /api/v1/production/{id}`
- `POST /api/v1/production/{id}/plan`
- `POST /api/v1/production/{id}/approve`
- `POST /api/v1/production/{id}/issue-materials`
- `POST /api/v1/production/{id}/start`
- `POST /api/v1/production/{id}/consumption`
- `POST /api/v1/production/{id}/complete`
- `POST /api/v1/production/{id}/cancel`

### Dashboard & Reports
- `GET /api/v1/dashboard/summary`
- `GET /api/v1/reports/current-stock`
- `GET /api/v1/reports/low-stock`
- `GET /api/v1/reports/purchases`
- `GET /api/v1/reports/sales`
- `GET /api/v1/reports/production`
- `GET /api/v1/reports/stock-transactions`
- `GET /api/v1/reports/raw-material-consumption`
- `GET /api/v1/reports/warehouse-inventory`
- `GET /api/v1/reports/product-stock`

---

## Standard JSON Response Envelope

All endpoints return a consistent JSON structure:

```json
{
  "success": true,
  "message": "Operation completed successfully",
  "data": {},
  "timestamp": "2026-11-26T10:30:00"
}
```

For architecture details, ER diagram, and concurrency design, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).
