# ForgeERP Role & Permission Matrix

- **Audit Execution ID:** `FORGE-QA-20261126-001`
- **Implemented Roles (5):** `ADMIN`, `MANAGER`, `SALES`, `PRODUCTION`, `WAREHOUSE`
- **Missing Role Reported (`DEF-001`):** `INVENTORY / STORE KEEPER` — Not implemented in `RoleName` enum or `roles` table. Inventory adjustments, transfers, GRNs, and raw material issuance are currently handled by `WAREHOUSE`, `MANAGER`, and `ADMIN`.

## 1. Backend REST API Authorization Matrix (`@PreAuthorize` + Service Scoping)

Legend: **ALLOW** = Permitted (`200/201`) | **OWN** = Permitted for own records/FG only | **DENY** = Blocked (`403`) | **N/A** = Endpoint not implemented

| Module / Capability | Endpoint | ADMIN | MANAGER | SALES | PRODUCTION | WAREHOUSE | INVENTORY (Missing) |
|---|---|---|---|---|---|---|---|
| **Auth** | `POST /auth/login`, `/forgot-password`, `/reset-password` | PUBLIC | PUBLIC | PUBLIC | PUBLIC | PUBLIC | N/A |
| **Auth** | `GET /auth/me`, `POST /auth/logout`, `/change-password` | ALLOW | ALLOW | ALLOW | ALLOW | ALLOW | N/A |
| **User Admin** | `POST /auth/register`, `/api/v1/users/**`, `GET /roles` | ALLOW | DENY | DENY | DENY | DENY | N/A |
| **Employees** | `GET /employees` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Employees** | `POST/PUT/DELETE /employees` | ALLOW | DENY | DENY | DENY | DENY | N/A |
| **Dashboard** | `GET /dashboard/summary` | ALLOW | ALLOW | DENY | ALLOW | ALLOW | N/A |
| **Dashboard** | `GET /dashboard/sales-summary` | ALLOW | ALLOW | OWN | DENY | DENY | N/A |
| **Products** | `GET /products`, `/products/{id}` | ALLOW | ALLOW | OWN (FG only; RM=403) | ALLOW | ALLOW | N/A |
| **Products** | `POST/PUT/DELETE /products` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Categories & Units** | `GET /categories`, `GET /units` | ALLOW | ALLOW | ALLOW | ALLOW | ALLOW | N/A |
| **Categories & Units** | `POST/PUT/DELETE /categories`, `/units` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Customers** | `GET/POST/PUT/DELETE /customers` | ALLOW | ALLOW | ALLOW | DENY | DENY* | N/A |
| **Suppliers** | `GET /suppliers` | ALLOW | ALLOW | DENY | DENY | ALLOW | N/A |
| **Suppliers** | `POST/PUT/DELETE /suppliers` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Warehouses** | `GET /warehouses` | ALLOW | ALLOW | ALLOW | ALLOW | ALLOW | N/A |
| **Warehouses** | `POST/PUT/DELETE /warehouses` | ALLOW | ALLOW | DENY | DENY | ALLOW | N/A |
| **Inventory** | `GET /inventory`, `/inventory/product/{id}` | ALLOW | ALLOW | OWN (FG only; RM=403) | ALLOW | ALLOW | N/A |
| **Inventory** | `GET /inventory/low-stock`, `/transactions` | ALLOW | ALLOW | DENY | ALLOW | ALLOW | N/A |
| **Inventory** | `POST /inventory/adjustments`, `/transfers` | ALLOW | ALLOW | DENY | DENY | ALLOW | N/A |
| **BOM** | `GET /boms/**`, `/calculate-requirements` | ALLOW | ALLOW | DENY | ALLOW | ALLOW | N/A |
| **BOM** | `POST/PUT /boms` | ALLOW | ALLOW | DENY | ALLOW | DENY | N/A |
| **BOM** | `POST /boms/{id}/activate`, `/deactivate` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Purchases** | `GET/POST/PUT /purchases`, `/submit`, `/receive`, `/receipts` | ALLOW | ALLOW | DENY | DENY | ALLOW | N/A |
| **Purchases** | `POST /purchases/{id}/approve`, `/cancel` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Production** | `GET /production/**` | ALLOW | ALLOW | DENY | ALLOW | ALLOW | N/A |
| **Production** | `POST /production`, `/plan`, `/start`, `/consumption` | ALLOW | ALLOW | DENY | ALLOW | DENY | N/A |
| **Production** | `POST /production/{id}/issue-materials` | ALLOW | ALLOW | DENY | ALLOW | ALLOW | N/A |
| **Production** | `POST /production/{id}/approve`, `/cancel` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Production** | `POST /production/{id}/complete` (**DEF-004**) | ALLOW | ALLOW | DENY | ALLOW (Self-credits stock!) | DENY | N/A |
| **Production** | `POST /production/{id}/reject` / `/modify` (**DEF-003**) | N/A | N/A | N/A | N/A | N/A | N/A |
| **Sales** | `GET /sales`, `/sales/{id}`, `/deliveries` | ALLOW | ALLOW | OWN | DENY | ALLOW | N/A |
| **Sales** | `POST /sales`, `PUT /sales/{id}` (DRAFT), `POST /confirm` | ALLOW | ALLOW | OWN | DENY | DENY | N/A |
| **Sales** | `POST /sales/{id}/deliver` | ALLOW | ALLOW | DENY | DENY | ALLOW | N/A |
| **Sales** | `POST /sales/{id}/cancel` | ALLOW | ALLOW | OWN (DRAFT only; CONFIRMED=403) | DENY | DENY | N/A |
| **Sales** | `DELETE /sales/{id}` | ALLOW | ALLOW | OWN (DRAFT only; CONFIRMED=403) | DENY | DENY | N/A |
| **Sales** | `POST /sales/{id}/request-delete` | ALLOW | ALLOW | OWN | DENY | DENY | N/A |
| **Sales** | `POST /sales/{id}/approve-delete`, `/reject-delete` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Notifications** | `GET /notifications`, `POST /{id}/read`, `/read-all` | OWN | OWN | OWN | OWN | OWN | N/A |
| **Reports** | `GET /reports/sales` | ALLOW | ALLOW | OWN | DENY | DENY | N/A |
| **Reports** | `GET /reports/purchases` | ALLOW | ALLOW | DENY | DENY | DENY | N/A |
| **Reports** | `GET /reports/production`, `/raw-material-consumption` | ALLOW | ALLOW | DENY | ALLOW | DENY | N/A |
| **Reports** | `GET /reports/current-stock`, `/low-stock`, `/product-stock` | ALLOW | ALLOW | DENY | ALLOW | ALLOW | N/A |
| **Reports** | `GET /reports/stock-transactions`, `/warehouse-inventory` | ALLOW | ALLOW | DENY | DENY | ALLOW | N/A |

> *Note (`DEF-010`): Backend rightly denies `WAREHOUSE` on `GET /api/v1/customers` (`403`), but `SalesPage.jsx` unconditionally fetches `/customers` on mount causing a background `403` error in the Warehouse UI.

## 2. Frontend Navigation Visibility Verified (Live Browser Audit)
| Role | Sidebar Menu Items Verified |
|---|---|
| **ADMIN** (10) | Dashboard, Master Data, Inventory & Warehouses, Bill of Materials, Purchases & GRN, Production, Sales & Delivery, Reports, Users & Roles, Settings |
| **MANAGER** (9) | Dashboard, Master Data, Inventory & Warehouses, Bill of Materials, Purchases & GRN, Production, Sales & Delivery, Reports, Settings |
| **WAREHOUSE** (8) | Dashboard, Master Data, Inventory & Warehouses, Bill of Materials, Purchases & GRN, Production, Sales & Delivery, Reports, Settings *(9 minus Users)* |
| **PRODUCTION** (7) | Dashboard, Master Data, Inventory & Warehouses, Bill of Materials, Production, Reports, Settings |
| **SALES** (5) | Dashboard, Master Data (Products-only), Inventory & Warehouses (FG-only), Sales & Delivery, Reports (Own Sales-only) |
