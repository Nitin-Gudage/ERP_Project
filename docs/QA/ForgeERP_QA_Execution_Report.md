# ForgeERP End-to-End QA Execution Report

- **Execution Identifier:** `FORGE-QA-20261126-001`
- **Execution Date:** 2026-11-26
- **Audited Stack:** Spring Boot 3.4.5 (`http://localhost:8080`), React 19 / Vite 6 (`http://localhost:5173`), MySQL 8.0.46 (`manufacturing_erp`, Flyway `V4`)
- **Machine-Readable Results:** `ForgeERP_QA_Results.json`, `ForgeERP_QA_Results.csv`

---

## Executive Metrics Summary (All 14 Required Metrics)

| # | Metric | Value |
|---|---|---|
| 1 | **Total Test Cases Executed** | **82** |
| 2 | **Passed Test Cases** | **67** |
| 3 | **Failed Test Cases** | **15** |
| 4 | **Blocked Test Cases** | **0** |
| 5 | **Pass Percentage** | **81.71%** |
| 6 | **Defect Severity Distribution** | **Critical: 2 | High: 2 | Medium: 4 | Low: 3** (Total: **11**) |
| 7 | **Role-Wise Test Results** | See Section 2 below (ADMIN, MANAGER, SALES, PRODUCTION, WAREHOUSE, ATTACKER, DBA) |
| 8 | **Scenario-Wise Results** | See Section 3 below (Scenarios 1, 2, 3 + Approvals, Production, Dispatch, Concurrency, UI, Restart) |
| 9 | **Database Persistence Results** | **10/10 Core Invariants PASSED (0 violations)**; 1 schema-gap FAIL (`DEF-006` missing `audit_logs`/`updated_by`) |
| 10 | **Security Results** | **100% PASS on Auth, RBAC, IDOR, JWT Tamper/`alg:none`/Revocation, SQLi** (20/20 security cases passed) |
| 11 | **Performance Observations** | Avg API latency **25ms – 246.6ms** across 10 endpoints; pagination max-size capped at `100`; 1 N+1 pattern identified (`DEF-008`) |
| 12 | **Critical Unresolved Defects** | **2 Critical** (`DEF-002`, `DEF-004`) + **2 High** (`DEF-003`, `DEF-005`) |
| 13 | **Regression Test Results** | Not applicable during audit-only phase (no application code was modified; baseline regression suite recorded in `ForgeERP_QA_Results.json`) |
| 14 | **Final ERP Release Recommendation** | **FAIL – Critical business or security issues remain.** |

---

## 1. Final ERP Release Recommendation

> ### VERDICT: **FAIL – Critical business or security issues remain.**

**Objective Justification:**
- **What Passed Strongly (Production-Grade Foundation):**
  - Authentication, HMAC-SHA JWT validation, logout `token_version` revocation, SQL injection protection, cross-user Sales & Notification IDOR isolation, and Spring `@PreAuthorize` RBAC across all 5 implemented roles passed **100%**.
  - MySQL `manufacturing_erp` ACID integrity, non-negative stock constraints, stock-ledger arithmetic, reservation sync, atomic multi-line rollback, pessimistic locking under simultaneous reservation/approval/dispatch races, and hard JVM restart persistence passed **100%** (**0 violations**).
  - The custom Sales role scoping (Sales-only dashboard, no raw material access, post-confirmation lock, DRAFT direct delete vs. CONFIRMED Manager/Admin Notification Bell delete approval with permanent `DELETED` audit tracking) passed **100%** in both live API and live React browser E2E testing.
- **Why Release Status Must Be `FAIL` Against the Enterprise Manufacturing ERP Audit Specification:**
  1. **`DEF-002` (Critical):** Confirming a partial-stock or zero-stock Sales Order does **not** automatically generate a `ProductionRequest` or notify Managers.
  2. **`DEF-004` (Critical):** `PRODUCTION` users can self-complete production orders and directly add finished goods to sellable inventory without a Manager Completion Report review/approval gate.
  3. **`DEF-003` (High):** Managers have no Production Rejection (with mandatory reason) or Modification-Request re-approval workflow.
  4. **`DEF-005` (High):** Backend permits partial dispatches (`PARTIALLY_DELIVERED`), violating the strict **"ALL PRODUCTS MUST BE DISPATCHED TOGETHER"** business rule, and lacks a dedicated Dispatch Authorization lifecycle.
  5. **Additional Non-Critical Gaps:** Missing `INVENTORY / STORE KEEPER` role (`DEF-001`), missing centralized `audit_logs`/`updated_by` (`DEF-006`), unmapped routes returning HTTP `500` instead of `404` (`DEF-009`), and Warehouse `/sales` UI firing an unauthorized `GET /customers` `403` (`DEF-010`).

---

## 2. Role-Wise Test Results
| Role | Total | Passed | Failed | Blocked | Pass % |
|---|---:|---:|---:|---:|---:|
| ADMIN | 4 | 3 | 1 | 0 | 75.0% |
| MANAGER | 18 | 12 | 6 | 0 | 66.7% |
| SALES | 24 | 22 | 2 | 0 | 91.7% |
| PRODUCTION | 16 | 14 | 2 | 0 | 87.5% |
| WAREHOUSE | 13 | 11 | 2 | 0 | 84.6% |
| UNAUTHENTICATED | 1 | 1 | 0 | 0 | 100.0% |
| SYSTEM | 1 | 0 | 1 | 0 | 0.0% |
| ATTACKER | 1 | 1 | 0 | 0 | 100.0% |
| ALL | 1 | 1 | 0 | 0 | 100.0% |
| DBA | 3 | 2 | 1 | 0 | 66.7% |

## 3. Phase & Scenario-Wise Test Results
| Phase | Total | Passed | Failed | Blocked | Pass % |
|---|---:|---:|---:|---:|---:|
| Phase 1 | 1 | 0 | 1 | 0 | 0.0% |
| Phase 2 | 1 | 1 | 0 | 0 | 100.0% |
| Phase 3 | 23 | 23 | 0 | 0 | 100.0% |
| Phase 4 | 6 | 4 | 2 | 0 | 66.7% |
| Phase 5 | 8 | 6 | 2 | 0 | 75.0% |
| Phase 6 | 8 | 7 | 1 | 0 | 87.5% |
| Phase 7 | 4 | 1 | 3 | 0 | 25.0% |
| Phase 8 | 5 | 4 | 1 | 0 | 80.0% |
| Phase 9 | 4 | 4 | 0 | 0 | 100.0% |
| Phase 12 | 9 | 7 | 2 | 0 | 77.8% |
| Phase 13 | 5 | 5 | 0 | 0 | 100.0% |
| Phase 10 | 3 | 2 | 1 | 0 | 66.7% |
| Phase 11 | 5 | 3 | 2 | 0 | 60.0% |

### Primary Business Scenarios Breakdown
- **Scenario 1 (All Products Available — `A=100, B=100, C=100`, Order `20/30/10`):** Core reservation, post-confirm Sales lock, Warehouse dispatch, stock deduction (`80/70/90`), 3 `SALES_OUT` ledger entries, and 0 production orders **PASSED** (`TC-P4-S1-001`). Note: no standalone Dispatch Authorization entity exists and final status is `DELIVERED` (`DEF-005`).
- **Scenario 2 (Partially Available — `A=100, B=20, C=10`, Order `100/50/40`):** Partial reservation (`A=100, B=20, C=10`) **PASSED** (`TC-P4-S2-001`); automatic 60-unit Production Request & Manager notification **FAILED** (`TC-P4-S2-002`, `DEF-002`); manual Production of `B=30, C=30` + combined 190-unit dispatch + exact RM/FG ledger math **PASSED** (`TC-P4-S2-003`).
- **Scenario 3 (Zero Stock — `A=0, B=0, C=0`, Order `50/40/30`):** Backorder confirmation succeeded with `0` reserved, but automatic 120-unit Production Request **FAILED** (`TC-P4-S3-001`, `DEF-002`); manual Production of `A=50, B=40, C=30` + combined 120-unit dispatch + exact RM/FG reconciliation **PASSED** (`TC-P4-S3-002`).

---

## 4. Performance Benchmark Observations (Phase 13 — 50 Live Requests)
| Endpoint | Min | Avg | P95 | Max |
|---|---:|---:|---:|---:|
| `GET /dashboard/summary` | 44.49 ms | 52.26 ms | 74.49 ms | 74.49 ms |
| `GET /dashboard/sales-summary` | 44.29 ms | 119.66 ms | 385.95 ms | 385.95 ms |
| `GET /products` | 26.46 ms | 88.79 ms | 171.85 ms | 171.85 ms |
| `GET /inventory` | 26.78 ms | 37.47 ms | 55.67 ms | 55.67 ms |
| `GET /sales` | 25.16 ms | 246.64 ms | 978.05 ms | 978.05 ms |
| `GET /production` | 27.38 ms | 30.07 ms | 32.69 ms | 32.69 ms |
| `GET /production/{id} (detail)` | 37.65 ms | 48.86 ms | 69.65 ms | 69.65 ms |
| `GET /reports/sales` | 28.46 ms | 32.74 ms | 40.39 ms | 40.39 ms |
| `GET /reports/current-stock` | 26.98 ms | 34.88 ms | 44.26 ms | 44.26 ms |
| `GET /notifications` | 22.81 ms | 27.58 ms | 32.83 ms | 32.83 ms |

- **Pagination Enforcement:** `GET /api/v1/products?page=0&size=500` was safely capped at `size = 100` by `PaginationUtils`.
- **N+1 Query Observation (`DEF-008`):** `GET /production/{id}` queries warehouse availability per BOM material row inside a loop (`ProductionOrderService.toResponse()`). Batching with an `IN` query will further reduce detail latency.

---

## 5. Complete Test Case Execution Log (82 Cases)
| TC ID | Phase | Module | Role | Scenario | Status | Defect | Actual Result (Summary) |
|---|---|---|---|---|---|---|---|
| `TC-P1-001` | Phase 1 | Roles & RBAC | ADMIN | Verify all required ERP roles exist (ADMIN, MANAGER, SALES, PRODUCTION, INVENTORY/STORE KEEPER, WAREHOUSE) | **FAIL** | `DEF-001` | 5 roles present (ADMIN, MANAGER, SALES, PRODUCTION, WAREHOUSE); INVENTORY/STORE KEEPER is missing |
| `TC-P2-001` | Phase 2 | Test Data Setup | ADMIN / MANAGER / SALES / PRODUCTION / WAREHOUSE | Create unique QA master data (7 users, 5 warehouses, 3 customers, 5 FGs, 5 RMs, 5 active BOMs, 3 PO+GRNs, opening FG inventory) | **PASS** | — | 7 users, 5 warehouses, 1 supplier, 3 customers, 5 RMs, 5 FGs, 5 ACTIVE BOMs, 3 RECEIVED POs + GRNs, 11 FG inventory rows persisted |
| `TC-P3-AUTH-ADMIN` | Phase 3 | Authentication | ADMIN | Login & JWT verification for ADMIN (qa_admin_001) | **PASS** | — | HTTP 200, JWT sub=qa_admin_001, uid=9, roles=["ROLE_ADMIN"], last_login_at=SET |
| `TC-P3-AUTH-MGR1` | Phase 3 | Authentication | MANAGER | Login & JWT verification for MANAGER (qa_mgr1_001) | **PASS** | — | HTTP 200, JWT sub=qa_mgr1_001, uid=10, roles=["ROLE_MANAGER"], last_login_at=SET |
| `TC-P3-AUTH-MGR2` | Phase 3 | Authentication | MANAGER | Login & JWT verification for MANAGER (qa_mgr2_001) | **PASS** | — | HTTP 200, JWT sub=qa_mgr2_001, uid=11, roles=["ROLE_MANAGER"], last_login_at=SET |
| `TC-P3-AUTH-SALES1` | Phase 3 | Authentication | SALES | Login & JWT verification for SALES (qa_sales1_001) | **PASS** | — | HTTP 200, JWT sub=qa_sales1_001, uid=12, roles=["ROLE_SALES"], last_login_at=SET |
| `TC-P3-AUTH-SALES2` | Phase 3 | Authentication | SALES | Login & JWT verification for SALES (qa_sales2_001) | **PASS** | — | HTTP 200, JWT sub=qa_sales2_001, uid=13, roles=["ROLE_SALES"], last_login_at=SET |
| `TC-P3-AUTH-PROD` | Phase 3 | Authentication | PRODUCTION | Login & JWT verification for PRODUCTION (qa_prod_001) | **PASS** | — | HTTP 200, JWT sub=qa_prod_001, uid=14, roles=["ROLE_PRODUCTION"], last_login_at=SET |
| `TC-P3-AUTH-WH` | Phase 3 | Authentication | WAREHOUSE | Login & JWT verification for WAREHOUSE (qa_wh_001) | **PASS** | — | HTTP 200, JWT sub=qa_wh_001, uid=15, roles=["ROLE_WAREHOUSE"], last_login_at=SET |
| `TC-P3-NEG-001` | Phase 3 | Security / Auth | UNAUTHENTICATED | Unauthenticated user accesses protected endpoints | **PASS** | — | /users:401, /sales:401, /production:401, /inventory:401, /dashboard/summary:401, /notifications:401 |
| `TC-P3-NEG-002` | Phase 3 | RBAC Authorization | SALES | Sales user attempts Manager production approval | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-003` | Phase 3 | RBAC Authorization | PRODUCTION | Production user attempts Manager production approval | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-004` | Phase 3 | RBAC Authorization | WAREHOUSE | Warehouse user attempts production approval | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-005` | Phase 3 | RBAC Authorization | WAREHOUSE | Warehouse (Inventory handler) attempts Sales Order creation | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-006` | Phase 3 | RBAC Authorization | MANAGER | Manager attempts Admin-only user management (list users) | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-007` | Phase 3 | RBAC Authorization | MANAGER | Manager attempts Admin-only user registration | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-008` | Phase 3 | RBAC Authorization | SALES | Sales user attempts accessing Raw Materials catalog | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-009` | Phase 3 | RBAC Authorization | SALES | Sales user attempts accessing Raw Material inventory | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-010` | Phase 3 | RBAC Authorization | SALES | Sales user attempts accessing full enterprise dashboard summary | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-011` | Phase 3 | RBAC Authorization | SALES | Sales user attempts accessing BOMs | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-012` | Phase 3 | RBAC Authorization | SALES | Sales user attempts accessing Purchase Orders | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-013` | Phase 3 | RBAC Authorization | PRODUCTION | Production user attempts viewing Sales Orders | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-NEG-014` | Phase 3 | RBAC Authorization | SALES | Sales user attempts stock adjustment | **PASS** | — | HTTP 403 (Access denied: you do not have permission to perform this action) |
| `TC-P3-IDOR-001` | Phase 3 | RBAC / IDOR Isolation | SALES (qa_sales2_001) | Sales User 2 attempts GET, PUT, CONFIRM, DELETE on Sales User 1 order | **PASS** | — | GET:403, PUT:403, CONFIRM:403, DELETE:403 |
| `TC-P3-SCOPE-001` | Phase 3 | Sales Scoping | SALES (qa_sales1_001 & qa_sales2_001) | Verify Sales Dashboard & Sales Report are strictly scoped to logged-in Sales user | **PASS** | — | salesDash=200, rep1Count=1, rep1AllOwn=true, rep2SeesRep1=false |
| `TC-P4-S1-001` | Phase 4 | Sales & Inventory (Scenario 1) | SALES -> WAREHOUSE | Scenario 1: All Products Available (A=100,B=100,C=100; Order A=20,B=30,C=10) end-to-end creation, reservation, post-confirm lock, and Warehouse dispatch | **PASS** | — | Confirm=200, SalesDeliver=403, SalesCancel=403, WhDeliver=200, FinalStatus=DELIVERED, ProdOrders=0, SalesOutTx=3 |
| `TC-P4-S2-001` | Phase 4 | Sales & Inventory (Scenario 2) | SALES | Scenario 2 Step 1-4: Confirm Sales Order with partial stock (A=100/100, B=20/50, C=10/40) and reserve available stock | **PASS** | — | HTTP 200, status=CONFIRMED, Reserved: A=100, B=20, C=10 |
| `TC-P4-S2-002` | Phase 4 | Sales -> Production Coupling (Scenario 2) | SYSTEM / MANAGER | Scenario 2 Step 5-6: Automatic Production Request for 60 shortage units (B=30, C=30) & Manager Notification | **FAIL** | `DEF-002` | Auto production orders/requests created: 0; Manager production notification: false |
| `TC-P4-S2-003` | Phase 4 | Production & Dispatch (Scenario 2) | PRODUCTION -> MANAGER -> WAREHOUSE | Scenario 2 Manual Fulfillment: Produce shortage (B=30, C=30), verify RM deduction & FG receipt, dispatch all 190 units together | **PASS** | — | Deliver=200, SO Status=DELIVERED, Final FG=FG-QA-A-001	0.0000	0.0000	0.0000; FG-QA-B-001	0.0000	0.0000	0.0000; FG-QA-C-001	0.0000	0.0000	0 |
| `TC-P4-S3-001` | Phase 4 | Sales & Inventory (Scenario 3) | SALES | Scenario 3 Step 1-3: Zero Stock Sales Order (A=50,B=40,C=30) confirmation & automatic 120-unit Production Request check | **FAIL** | `DEF-002` | Confirm=200 (status=CONFIRMED, all reserved=0), BUT auto Production Request count=0 (missing) |
| `TC-P4-S3-002` | Phase 4 | Production & Dispatch (Scenario 3) | PRODUCTION -> MANAGER -> WAREHOUSE | Scenario 3 Manual Fulfillment: Manufacture A=50, B=40, C=30 (auto-issue on start), add FG stock, dispatch all 120 units together | **PASS** | — | Deliver=200, SO Status=DELIVERED, Final FG=FG-QA-A-001	0.0000	0.0000	0.0000; FG-QA-B-001	0.0000	0.0000	0.0000; FG-QA-C-001	0.0000	0.0000	0 |
| `TC-P5-C1` | Phase 5 | Manager Approval | MANAGER (qa_mgr1_001) | CASE 1: Manager approves production order; status=APPROVED, history & manager ID recorded | **PASS** | — | HTTP 200, status=APPROVED, approvedBy=qa_mgr1_001 |
| `TC-P5-C2` | Phase 5 | Manager Approval | MANAGER (qa_mgr1_001) | CASE 2: Manager rejects production request with mandatory rejection reason | **FAIL** | `DEF-003` | /reject returned HTTP 500 (endpoint absent); /cancel returned HTTP 200 (status=CANCELLED, no reason accepted) |
| `TC-P5-C3` | Phase 5 | Manager Approval | MANAGER (qa_mgr1_001) | CASE 3: Manager requests modification on production request requiring reapproval | **FAIL** | `DEF-003` | No modification-request endpoint, state, or edit endpoint for ProductionOrder exists |
| `TC-P5-C4` | Phase 5 | Manager Approval / Production | PRODUCTION (qa_prod_001) | CASE 4: Production team attempts to start cancelled/rejected production order | **PASS** | — | HTTP 400 (Only APPROVED production orders can be started. Current status: CANCELLED) |
| `TC-P5-C5` | Phase 5 | Manager Approval | MANAGER (qa_mgr1_001) | CASE 5: Manager attempts duplicate approval on already APPROVED production order | **PASS** | — | HTTP 400 (Only DRAFT or PLANNED production orders can be approved. Current status: APPROVED) |
| `TC-P5-C6` | Phase 5 | Manager Approval (Concurrency) | MANAGER x2 (Concurrent) | CASE 6: Two managers (qa_mgr1_001 & qa_mgr2_001) approve the same production order simultaneously | **PASS** | — | mgr1=200, mgr2=400; DB approved_by=10, APPROVED history rows=1 |
| `TC-P5-C7` | Phase 5 | Sales Delete Approval & Notifications | SALES -> MANAGER | Confirmed Sales Order delete approval lifecycle (Sales direct delete 403 -> request -> Manager notification -> Reject -> Re-request -> Approve -> DELETED & stock released) | **PASS** | — | directDel=403, reqDel=200, mgrNotif=true, rej=200, salesRejNotif=true, app=200, salesAppNotif=true |
| `TC-P5-C8` | Phase 5 | Purchase Approval (Concurrency) | MANAGER x2 (Concurrent) | Two managers simultaneously approve the same Purchase Order | **PASS** | — | mgr1=409, mgr2=200 |
| `TC-P6-NEG-001` | Phase 6 | Production | PRODUCTION | Production attempts to start DRAFT order without Manager approval | **PASS** | — | HTTP 400 (Only APPROVED production orders can be started. Current status: DRAFT) |
| `TC-P6-NEG-002` | Phase 6 | Production | WAREHOUSE | Duplicate raw material issuance on same production order | **PASS** | — | 1st=200, 2nd=400 (Materials have already been issued for production order PROD-20261126194111-5285) |
| `TC-P6-NEG-003` | Phase 6 | Production | PRODUCTION | Production attempts to consume unavailable raw material quantity (99,999 units) | **PASS** | — | HTTP 409 (Insufficient available stock of 'QA LED Chipset 15W (FORGE-QA-20261126-001)' in warehouse 'QA Warehouse Ops & Concurrency (FORGE-Q |
| `TC-P6-NEG-004` | Phase 6 | Production | PRODUCTION | Production attempts completion exceeding planned quantity (18+5=23 > 20) | **PASS** | — | HTTP 400 (Total produced (18.0000) + rejected (5.0000) = 23.0000 exceeds planned production quantity (20.0000)) |
| `TC-P6-NEG-005` | Phase 6 | Production | PRODUCTION | Production submits negative quantity (-5) and missing required producedQuantity | **PASS** | — | negative=400, missingField=400 |
| `TC-P6-HAPPY-001` | Phase 6 | Production | PRODUCTION / MANAGER / WAREHOUSE | End-to-end Production execution: DRAFT->PLANNED->APPROVED->ISSUED->IN_PROGRESS->Extra Consumption(+2)->COMPLETED (18 accepted, 2 rejected) | **PASS** | — | Complete=200, RM1: 2000->1978 (delta -22), FG_A: 100->118 (delta +18) |
| `TC-P6-NEG-006` | Phase 6 | Production | PRODUCTION | Production submits duplicate completion on already COMPLETED order | **PASS** | — | HTTP 400 (Production order PROD-20261126194111-5285 is already COMPLETED), FG_A=118 |
| `TC-P6-NEG-007` | Phase 6 | Production Governance | PRODUCTION (qa_prod_001) | Production attempts to self-approve/finalize completion into inventory without Manager approval | **FAIL** | `DEF-004` | ROLE_PRODUCTION called /complete and received HTTP 200; 18 units immediately credited to inventories without Manager sign-off |
| `TC-P7-C1` | Phase 7 | Production Completion Approval | MANAGER | CASE 1: Manager reviews & approves Production Completion Report before adding FG to inventory | **FAIL** | `DEF-004` | Not implemented; /complete immediately adds FG to inventory with no Manager approval step or order re-evaluation |
| `TC-P7-C2` | Phase 7 | Production Completion Approval | MANAGER | CASE 2: Manager rejects Completion Report with reason; FG not dispatchable & order returns to rework | **FAIL** | `DEF-004` | Not implemented; completed production orders are terminal and cannot be rejected or returned to rework |
| `TC-P7-C3` | Phase 7 | Production Completion Approval | PRODUCTION / MANAGER | CASE 3: Partial accepted production (Planned=100, Accepted=90, Rejected=10) - verify only 90 added & check remaining 10 unit replenishment | **FAIL** | `DEF-002` | Stock math accurate: FG_D increased by +90 (90 accepted, 10 excluded), BUT order marked COMPLETED with no automatic 10-unit replenishment re |
| `TC-P7-C4` | Phase 7 | Production Completion Approval | PRODUCTION | CASE 4: Overproduction attempt (Planned=10, Produced=15) blocked without approval | **PASS** | — | HTTP 400 (Total produced (15.0000) + rejected (0.0000) = 15.0000 exceeds planned production quantity (10.0000)); FG_D unchanged (190) |
| `TC-P8-C4` | Phase 8 | Warehouse & Dispatch | WAREHOUSE / SALES | CASE 4: Dispatch without authorization (Warehouse on DRAFT order; Sales user on CONFIRMED order) | **PASS** | — | WhOnDraft=400, SalesOnConfirmed=403 |
| `TC-P8-C2` | Phase 8 | Warehouse & Dispatch (Atomicity) | WAREHOUSE | CASE 2: One product short by 1 unit (A=19/20, B=20/20) - attempt full dispatch & verify atomic rollback | **PASS** | — | HTTP 409 (Insufficient stock to deliver 'QA Product A - LED Bulb 15W (FORGE-QA-20261126-001)' from warehouse 'QA Warehouse Transfer Target ( |
| `TC-P8-C3` | Phase 8 | Warehouse & Dispatch | WAREHOUSE | CASE 3: Strict Rule "ALL PRODUCTS MUST BE DISPATCHED TOGETHER" - Warehouse attempts partial dispatch (Product B only) | **FAIL** | `DEF-005` | Backend ACCEPTED partial dispatch with HTTP 200 (SO status=PARTIALLY_DELIVERED, DEL=DEL-20261126194116-2255) |
| `TC-P8-C5-C6` | Phase 8 | Warehouse & Dispatch | WAREHOUSE | CASE 5 & 6: Complete dispatch once + reject duplicate dispatch (same idempotency key & new key on DELIVERED order) | **PASS** | — | 1st=200, dupKey=409, dupAfterDel=400, B: 100->90 |
| `TC-P8-C7` | Phase 8 | Warehouse & Dispatch | MANAGER | CASE 7: Verify cancel behavior on delivered order & check dispatch cancellation support | **PASS** | — | HTTP 400 (Cannot cancel a sales order that is delivered or already deleted); no dispatch reversal/return workflow implemented |
| `TC-P9-001` | Phase 9 | Inventory Adjustments | WAREHOUSE | Positive adjustment (+10), negative adjustment (-5), and negative stock prevention (-9999) | **PASS** | — | +10:200, -5:200, -9999:409; final=105 |
| `TC-P9-002` | Phase 9 | Inventory Transfers | WAREHOUSE | Inter-warehouse transfer (15 units OPS -> ALT) and same-warehouse transfer rejection | **PASS** | — | sameWh=400, transfer=200, OPS=90, ALT=15 |
| `TC-P9-003` | Phase 9 | Inventory Reservations | SALES -> MANAGER | Reserve 25 units on Sales Order confirmation and release full reservation on Manager cancellation | **PASS** | — | cancel=200 / During: 90.0000	25.0000	65.0000 / After: 90.0000	0.0000	90.0000 |
| `TC-P9-CONC-001` | Phase 9 | Inventory Concurrency | SALES x2 (Concurrent) | Concurrent Reservation Race: Two independent Sales Orders (40 + 40 = 80) compete simultaneously for 50 available units of Product E | **PASS** | — | SO1=200 (reserved=40), SO2=200 (reserved=10), sumReserved=50 |
| `TC-P12-VAL-001` | Phase 12 | Sales Input Validation | SALES | Edge cases 2-6: Empty SO, Invalid Product ID, Invalid Customer ID, Zero Qty, Negative Qty, Raw Material in SO, Duplicate Line, Invalid Dates | **PASS** | — | empty=400, invProd=404, invCust=404, zero=400, neg=400, sellRM=400, dupLine=400, badDate=400 |
| `TC-P12-EDGE-001` | Phase 12 | Sales Order Idempotency | SALES | Edge Case 1: Duplicate identical Sales Order submission | **FAIL** | `DEF-007` | Both succeeded: SO1=SO-20261126194119-1367 (201), SO2=SO-20261126194119-6964 (201) |
| `TC-P12-EDGE-016` | Phase 12 | Warehouse Concurrency | WAREHOUSE x2 (Concurrent) | Edge Case 16: Two simultaneous dispatch calls (different idempotency keys) on same CONFIRMED Sales Order | **PASS** | — | call1=400, call2=200; A: 118->108; deliveries=1 |
| `TC-P12-EDGE-021` | Phase 12 | Immutability Controls | SALES / PRODUCTION | Edge Cases 21 & 22: Attempt modifying Sales Order after confirmation/reservation & Production Order after approval | **PASS** | — | PUT SO=400 (Only DRAFT sales orders can be updated. Current status: CONFIRMED); PUT PROD=405 |
| `TC-P12-EDGE-007` | Phase 12 | Production Stock Validation | MANAGER | Edge Case 7: Attempt approving Production Order (50,000 units) when Raw Materials are insufficient | **PASS** | — | HTTP 409 (Insufficient raw materials in warehouse 'QA Warehouse Ops & Concurrency (FORGE-QA-20261126-001)': QA LED Chipset 15W (FORGE-QA-202 |
| `TC-P12-DRAFT-DEL` | Phase 12 | Sales Draft Deletion Policy | SALES | Sales deletes DRAFT order directly without Manager approval (excluded from reports) | **PASS** | — | HTTP 200, DB row count=0 |
| `TC-P13-SEC-001` | Phase 13 | JWT Security | ATTACKER | JWT role manipulation (SALES->ADMIN payload tamper), alg:none attack, and expired token attack | **PASS** | — | tampered=401, algNone=401, expired=401 |
| `TC-P13-SEC-002` | Phase 13 | Session / Token Revocation | MANAGER (qa_mgr2_001) | Server-side JWT invalidation via token_version increment on logout | **PASS** | — | logout=200, reuseAfterLogout=401, DB token_version=1 |
| `TC-P13-SEC-003` | Phase 13 | SQL Injection Security | ADMIN | SQL injection payloads in /products, /sales, /inventory search parameters | **PASS** | — | statuses=[200,200,200],matches=[0,0,0] / statuses=[200,200,200],matches=[0,0,0] / statuses=[200,200,200],matches=[0,0,0] |
| `TC-P13-SEC-004` | Phase 13 | IDOR Security (Notifications) | SALES (qa_sales1_001) | Sales user attempts to mark Manager notification as read via notification ID | **PASS** | — | HTTP 403 |
| `TC-P13-PERF-001` | Phase 13 | Performance & Pagination | ALL ROLES | Pagination cap (size=500 -> max 100) and API response time benchmark across 10 endpoints (50 requests) | **PASS** | — | size=500 capped to 100; max avg latency = 246.64ms across 10 endpoints |
| `TC-P10-DB-001` | Phase 10 | Database Integrity (MySQL) | DBA / QA AUDITOR | Verify Available = OnHand - Reserved and non-negative constraints across all inventories rows | **PASS** | — | INV_FORMULA_VIOLATIONS=0, INV_NEGATIVE_VIOLATIONS=0, RESERVATION_SYNC_MISMATCH=0 |
| `TC-P10-DB-002` | Phase 10 | Database Integrity (MySQL) | DBA / QA AUDITOR | Verify Stock Transaction ledger math (previous_stock + quantity = updated_stock) & actor attribution across all 70 QA transactions | **PASS** | — | TX_LEDGER_MATH_VIOLATIONS=0, TX_NULL_USER_VIOLATIONS=0 |
| `TC-P10-DB-003` | Phase 10 | Database Audit Schema (MySQL) | DBA / QA AUDITOR | Verify actor tracking (created_by, confirmed_by, approved_by, delete_reviewed_by) and check for centralized audit_logs / updated_by / stock_reservations tables | **FAIL** | `DEF-006` | Actor FKs 100% populated (0 NULL violations on SO/PROD/DEL/TX), BUT no audit_logs, user_activity_logs, stock_reservations, production_reques |
| `TC-P11-UI-001` | Phase 11 | Frontend E2E (SALES) | SALES (qa_sales1_001) | SALES login, Sales-only dashboard, 5-item sidebar, Master Data Products-only view (no Cost/Actions/Raw Materials), Product Detail popup | **PASS** | — | Dashboard showed 4 Sales KPIs only; 5 exact sidebar links; Master Data showed Finished Products only without Cost/Actions; Product Detail mo |
| `TC-P11-UI-002` | Phase 11 | Frontend E2E (SALES -> MANAGER) | SALES -> MANAGER | UI Sales Order creation, confirm + post-confirm lock, page refresh persistence, delete approval request, Manager Notification Bell approval & permanent DELETED tracking | **PASS** | — | SO-20261126194649-7192 created, confirmed (Lock icon shown), persisted on reload, Delete Pending badge shown, Manager Bell approved, status  |
| `TC-P11-UI-003` | Phase 11 | Frontend E2E (MANAGER) | MANAGER (qa_mgr1_001) | Manager navigation (9 links, no Users), Production workspace detail modal, and verification of Manager Rejection / Completion Approval screens | **FAIL** | `DEF-003` | Materials & status history rendered cleanly, BUT no Reject / Request Modification / Completion Approval UI exists |
| `TC-P11-UI-004` | Phase 11 | Frontend E2E (WAREHOUSE) | WAREHOUSE (qa_wh_001) | Warehouse Inventory Adjust Stock modal (Product/Raw Material selector) and /sales Deliver button access without API errors | **FAIL** | `DEF-010` | Adjust modal selector & Deliver icon worked, BUT loading /sales triggered background GET /api/v1/customers returning HTTP 403 Forbidden |
| `TC-P11-UI-005` | Phase 11 | Frontend E2E (PRODUCTION & ADMIN) | PRODUCTION & ADMIN | Production role navigation (7 links, /production & /bom) + Admin role (/users listing all 7 QA users & /settings Dark/Light theme toggle) | **PASS** | — | All checks passed; 0 JS runtime errors, 0 failed network requests during Production & Admin sessions |
| `TC-P12-EDGE-017` | Phase 12 | Transaction Rollback & DB Resilience | WAREHOUSE / SYSTEM | Edge Case 17: Controlled transactional failure mid-operation (multi-line delivery failure on line 2) and HikariCP / MySQL constraint rollback verification | **PASS** | — | Confirmed 100% atomic rollback on mid-transaction failure (0 deliveries, B untouched). Note: live MySQL service stop/kill was not executed t |
| `TC-P12-EDGE-018-019` | Phase 12 | Server Restart Persistence | MANAGER / SYSTEM | Edge Cases 18 & 19: Hard JVM kill & restart during PENDING Manager approval (SO-20261126194120-8915) and IN_PROGRESS Production (PROD-20261126194114-4656) | **PASS** | — | After hard kill & reboot: SO=CONFIRMED/delReq=PENDING/pendNotif=True, PROD=IN_PROGRESS/matIssued=True/histCount=3; stateless JWT remained va |
| `TC-P12-ERR-500` | Phase 12 | API Error Handling | MANAGER | Requesting an unmapped/non-existent API endpoint returns proper HTTP 404 Not Found instead of HTTP 500 | **FAIL** | `DEF-009` | Returned HTTP 500 Internal Server Error ("An unexpected internal error occurred") because GlobalExceptionHandler lacks a NoResourceFoundExce |
