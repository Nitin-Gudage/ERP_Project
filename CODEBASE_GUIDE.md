# Manufacturing ERP Backend — Beginner's Codebase Guide

This Spring Boot 3 (Java 17) REST API powers the **VoltCraft Manufacturing ERP**.
Every module follows the exact same clean 4-layer pattern so you can navigate any feature quickly:

```text
Controller  -->  Service  -->  Repository  -->  Database (MySQL)
 (HTTP API)    (Business     (JPA Queries)      (Flyway V1..V16)
                Rules)
```

---

## 1. The 6 Active User Roles

| Role | What They Own |
| :--- | :--- |
| `ADMIN` | Full system access, Users & Roles management, Company Identity settings, all approvals |
| `MANAGER` | Approves Sales Orders, Purchase Requisitions (PR), Purchase Orders (PO), Production & Dispatch |
| `SALES` | Creates/submits Sales Orders (prices & GST auto-locked from Product Master), views finished goods & out-of-stock items |
| `PRODUCTION` | Checks & reserves BOM raw materials, raises PRs for shortages, starts production, submits completed batches to QA |
| `QA` | Inspects completed production batches and either **Passes** (stores in warehouse) or **Fails** (returns to rework) |
| `WAREHOUSE` | Receives supplier POs via quality-inspected GRN, packs authorized dispatch orders, confirms final dispatch & invoice |

---

## 2. End-to-End 6-Stage Manufacturing Workflow

1. **Stage 1 — Sales Order & Stock Review** (`sales/service/SalesOrderService.java`)
   - Sales creates a `DRAFT` order and submits it (`PENDING_APPROVAL`).
   - Manager opens the Stock Review popup:
     - **Full stock available:** Approve for Dispatch → reserves finished goods → goes directly to Stage 5.
     - **Shortage detected:** Approve for Production → auto-creates linked Production Order(s) for the shortage.
2. **Stage 2 — Production Raw Material Check** (`production/service/ProductionOrderService.java`)
   - Production checks BOM raw material availability against warehouse stock.
   - Once all raw materials are available, Production clicks **Reserve Raw Materials** (`MATERIALS_RESERVED`), which unlocks **Start Production**.
3. **Stage 3 — Purchase Requisition (PR) → PO → GRN** (`requisition/` & `purchase/`)
   - If raw materials are short, Production raises a PR (`PENDING_APPROVAL`).
   - Manager approves the PR and converts it into a Supplier Purchase Order (`PO`).
   - Warehouse posts a Quality-Inspected **GRN** (`Received = Accepted + Rejected + Damaged`); only `Accepted` units enter stock.
4. **Stage 4 — Production Execution & QA Gate** (`production/service/ProductionOrderService.java`)
   - Production starts (`IN_PROGRESS`) and submits finished batch counts (`QUALITY_INSPECTION`).
   - **QA Team** inspects the batch:
     - **Pass:** Adds accepted finished goods to warehouse inventory (`COMPLETED`) and notifies Manager for Stage 5.
     - **Fail:** Returns batch to `IN_PROGRESS` for rework with mandatory remarks.
5. **Stage 5 — Dispatch Authorization & Warehouse Packing** (`sales/service/SalesOrderService.java`)
   - Manager reviews readiness and authorizes Warehouse Dispatch (`AUTHORIZED`).
   - Warehouse packs the order (`READY_TO_DISPATCH`) and confirms final complete dispatch.
6. **Stage 6 — Auto Tax Invoice & Lock** (`invoice/service/InvoiceService.java`)
   - Confirming dispatch deducts reserved stock, marks the Sales Order `COMPLETED` (locked against edit/delete), and generates the GST Tax Invoice.

---

## 3. Folder Map (`src/main/java/com/erp/`)

| Package | Purpose |
| :--- | :--- |
| `security/` | JWT token generation, `JwtAuthenticationFilter`, and `SecurityConfig` |
| `auth/` | Login, user registration, logout (`tokenVersion`), password change/reset |
| `user/` & `role/` | User accounts and role management |
| `product/`, `category/`, `unit/`, `customer/`, `supplier/`, `employee/`, `warehouse/` | Master data CRUD modules |
| `inventory/` & `stocktransaction/` | Live stock (`available = onHand - reserved`) and immutable stock ledger |
| `bom/` | Bill of Materials recipes and raw material requirement calculations |
| `sales/` | Sales Orders, Stock Review, Dispatch Authorization, Deliveries |
| `production/` | Production Orders, BOM material checks, reservations, QA Pass/Fail |
| `requisition/` | Purchase Requisitions (PR) and PR-to-PO conversion |
| `purchase/` | Supplier Purchase Orders (PO) and Quality-Inspected GRN |
| `invoice/` | Auto-generated GST Tax Invoices and payment status tracking |
| `mrp/` | Automatic linking between Sales Orders, Production Orders, and POs |
| `notification/` & `audit/` | In-app role notifications and immutable approval/audit logs |
| `dashboard/` | Role-scoped KPIs and analytical reports |
| `src/main/resources/db/migration/` | Flyway SQL migrations (`V1` through `V16`) |

---

## 4. Running & Building

- **Run locally:** Start `ManufacturingErpApplication` in Spring Tool Suite (STS) or run `.\mvnw.cmd spring-boot:run` (runs on port `8080`).
- **Build JAR:** `.\mvnw.cmd package -DskipTests`
- **API Docs:** `http://localhost:8080/swagger-ui.html`
