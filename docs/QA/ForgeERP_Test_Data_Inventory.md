# ForgeERP QA Test Data Inventory

- **Execution Identifier:** `FORGE-QA-20261126-001`
- **Persistence Policy:** **ALL test records created during this audit remain permanently persisted in MySQL `manufacturing_erp`** (zero records truncated or cleaned up after testing; only the explicit DRAFT direct-delete test case `TC-P12-DRAFT-DEL` validated the hard-delete of an unconfirmed draft).
- **Security Note:** Passwords and JWT tokens are intentionally omitted from this inventory.

## 1. Dedicated QA User Accounts (7 Active Users)
| User ID | Username | Role(s) | Purpose |
|---|---|---|---|
| 9 | `qa_admin_001` | `ADMIN` | Admin master data, user management, settings verification |
| 10 | `qa_mgr1_001` | `MANAGER` | Primary approver (BOMs, POs, Production, Sales delete requests) |
| 11 | `qa_mgr2_001` | `MANAGER` | Concurrent dual-manager approval race tests & logout token revocation |
| 12 | `qa_sales1_001` | `SALES` | Primary Sales user (Scenarios 1–3, delete approval, UI E2E) |
| 13 | `qa_sales2_001` | `SALES` | Cross-user IDOR isolation & concurrent reservation race partner |
| 14 | `qa_prod_001` | `PRODUCTION` | BOM creation, production lifecycle, consumption & negative tests |
| 15 | `qa_wh_001` | `WAREHOUSE` | Procurement GRN, adjustments, transfers, sales dispatch & concurrency |

## 2. Isolated QA Warehouses (5)
| Warehouse ID | Code | Name | Audit Purpose |
|---|---|---|---|
| 3 | `WH-QA-S1-001` | QA Warehouse Scenario 1 (`FORGE-QA-20261126-001`) | Scenario 1 (Initial A=100, B=100, C=100) |
| 4 | `WH-QA-S2-001` | QA Warehouse Scenario 2 (`FORGE-QA-20261126-001`) | Scenario 2 (Initial A=100, B=20, C=10; RM=2000) |
| 5 | `WH-QA-S3-001` | QA Warehouse Scenario 3 (`FORGE-QA-20261126-001`) | Scenario 3 (Initial A=0, B=0, C=0; RM=2000) |
| 6 | `WH-QA-OPS-001` | QA Warehouse Ops & Concurrency (`FORGE-QA-20261126-001`) | Phases 5–9, 11–12 ops, concurrency race (E=50) |
| 7 | `WH-QA-ALT-001` | QA Warehouse Transfer Target (`FORGE-QA-20261126-001`) | Transfers & Phase 8 short-by-1 / partial dispatch |

## 3. Master Data (1 Category, 1 Supplier, 3 Customers, 5 Raw Materials, 5 Finished Goods, 5 Active BOMs)
- **Category:** ID `7` — `QA Electronics (FORGE-QA-20261126-001)`
- **Supplier:** ID `4` — `SUP-QA-001` (`QA Semiconductor Supply`)
- **Customers (3):**
  - ID `3`: `CUST-QA-001` — Horizon Retail QA
  - ID `4`: `CUST-QA-002` — Zenith Distributors QA
  - ID `5`: `CUST-QA-003` — Vertex Enterprise QA
- **Raw Materials (5):**
  - ID `32`: `RM-QA-001` (QA LED Chipset 15W)
  - ID `33`: `RM-QA-002` (QA Smart Driver PCB)
  - ID `34`: `RM-QA-003` (QA Aluminum Housing)
  - ID `35`: `RM-QA-004` (QA BLDC Copper Coil)
  - ID `36`: `RM-QA-005` (QA Polycarbonate Diffuser)
- **Finished Goods (5) & Active BOMs (5):**
  - ID `37`: `FG-QA-A-001` (Product A — LED Bulb 15W) | `BOM-QA-A-001` (`1x RM1 + 1x RM2 + 1x RM5`)
  - ID `38`: `FG-QA-B-001` (Product B — Smart TV 50in) | `BOM-QA-B-001` (`2x RM2 + 1x RM3`)
  - ID `39`: `FG-QA-C-001` (Product C — BLDC Fan) | `BOM-QA-C-001` (`1x RM3 + 1x RM4`)
  - ID `40`: `FG-QA-D-001` (Product D — Induction 2200W) | `BOM-QA-D-001` (`1x RM2 + 1x RM4`)
  - ID `41`: `FG-QA-E-001` (Product E — Surge Strip 8S) | `BOM-QA-E-001` (`1x RM3 + 2x RM5`)

## 4. Persisted Transactional Records (All Retained in MySQL)
### Purchase Orders (4) & Goods Receipts (3)
| PO ID | PO Number | Status | Created By | Approved By | Purpose |
|---|---|---|---|---|---|
| 1 | `PO-20261126193853-1311` | `RECEIVED` | 15 (`qa_wh_001`) | 10 (`qa_mgr1_001`) | RM Stock for WH-QA-S2-001 (2,000 each) |
| 2 | `PO-20261126193853-9357` | `RECEIVED` | 15 (`qa_wh_001`) | 10 (`qa_mgr1_001`) | RM Stock for WH-QA-S3-001 (2,000 each) |
| 3 | `PO-20261126193854-3670` | `RECEIVED` | 15 (`qa_wh_001`) | 10 (`qa_mgr1_001`) | RM Stock for WH-QA-OPS-001 (2,000 each) |
| 4 | `PO-20261126193908-3213` | `APPROVED` | 15 (`qa_wh_001`) | 11 (`qa_mgr2_001`) | Concurrent Dual-Manager PO Approval Race |

### Sales Orders (15 Persisted — Covering Every Lifecycle State)
| SO ID | SO Number | Status | Delete Status | Created By | Confirmed By | Reviewed By | Grand Total (INR) | Scenario / Purpose |
|---|---|---|---|---|---|---|---|---|
| 8 | `SO-20261126193859-5658` | `DRAFT` | `NONE` | 12 | — | — | 755.20 | Phase 3 IDOR Isolation Test |
| 9 | `SO-20261126193859-9072` | `DELIVERED` | `NONE` | 12 | 12 | — | 1,159,232.00 | Phase 4 Scenario 1 (All Available) |
| 10 | `SO-20261126193901-1436` | `DELIVERED` | `NONE` | 12 | 12 | — | 2,042,580.00 | Phase 4 Scenario 2 (Partially Available) |
| 11 | `SO-20261126193903-6263` | `DELIVERED` | `NONE` | 12 | 12 | — | 1,615,420.00 | Phase 4 Scenario 3 (Zero Stock) |
| 12 | `SO-20261126193907-8099` | `DELETED` | `APPROVED` | 12 | 12 | 10 | 43,365.00 | Phase 5 API Sales Delete Reject -> Approve Flow |
| 13 | `SO-20261126194115-2718` | `PARTIALLY_DELIVERED` | `NONE` | 12 | 12 | — | 750,952.00 | Phase 8 Short-by-1 Rollback & Partial Dispatch Test |
| 14 | `SO-20261126194116-5022` | `DELIVERED` | `NONE` | 12 | 12 | — | 371,700.00 | Phase 8 Complete & Duplicate Dispatch Test |
| 15 | `SO-20261126194118-3926` | `CANCELLED` | `NONE` | 12 | 12 | — | 91,450.00 | Phase 9 Reservation Release on Cancel |
| 16 | `SO-20261126194119-4588` | `CONFIRMED` | `NONE` | 12 | 12 | — | 32,096.00 | Phase 9 Concurrent Reservation Race 1 (40 reserved) |
| 17 | `SO-20261126194119-6337` | `CONFIRMED` | `NONE` | 13 | 13 | — | 32,096.00 | Phase 9 Concurrent Reservation Race 2 (10 reserved) |
| 18 | `SO-20261126194119-1367` | `DRAFT` | `NONE` | 12 | — | — | 377.60 | Phase 12 Duplicate SO Submission 1 |
| 19 | `SO-20261126194119-6964` | `DRAFT` | `NONE` | 12 | — | — | 377.60 | Phase 12 Duplicate SO Submission 2 |
| 20 | `SO-20261126194119-9282` | `DELIVERED` | `NONE` | 12 | 12 | — | 3,776.00 | Phase 12 Concurrent Dispatch Race |
| 22 | `SO-20261126194120-8915` | `CONFIRMED` | `PENDING` | 12 | 12 | — | 1,132.80 | Phase 12 Hard JVM Restart Pending Approval |
| 24 | `SO-20261126194649-7192` | `DELETED` | `APPROVED` | 12 | 12 | 10 | 755.20 | Phase 11 Live Browser UI E2E & Bell Approval |

### Production Orders (12 Persisted)
| Prod ID | Order Number | Status | Planned | Accepted | Rejected | Materials Issued | Approved By | Purpose |
|---|---|---|---|---|---|---|---|---|
| 1 | `PROD-20261126193856-8815` | `APPROVED` | 5 | 0 | 0 | No | 10 | Phase 3 RBAC + Phase 5 Case 1 & 5 |
| 2 | `PROD-20261126193901-6879` | `COMPLETED` | 30 | 30 | 0 | Yes | 10 | Scenario 2 Product B Shortage |
| 3 | `PROD-20261126193901-5940` | `COMPLETED` | 30 | 30 | 0 | Yes | 10 | Scenario 2 Product C Shortage |
| 4 | `PROD-20261126193904-3895` | `COMPLETED` | 50 | 50 | 0 | Yes | 10 | Scenario 3 Product A Zero-Stock |
| 5 | `PROD-20261126193904-2757` | `COMPLETED` | 40 | 40 | 0 | Yes | 10 | Scenario 3 Product B Zero-Stock |
| 6 | `PROD-20261126193905-6576` | `COMPLETED` | 30 | 30 | 0 | Yes | 10 | Scenario 3 Product C Zero-Stock |
| 7 | `PROD-20261126193906-6949` | `CANCELLED` | 10 | 0 | 0 | No | — | Phase 5 Cancel/Reject & Start-Cancelled Denial |
| 8 | `PROD-20261126193907-6472` | `APPROVED` | 8 | 0 | 0 | No | 10 | Phase 5 Concurrent Dual-Manager Approval |
| 9 | `PROD-20261126194111-5285` | `COMPLETED` | 20 | 18 | 2 | Yes | 10 | Phase 6 Happy Path + Extra RM Consumption (+2) |
| 10 | `PROD-20261126194114-7147` | `COMPLETED` | 100 | 90 | 10 | Yes | 10 | Phase 7 Case 3 Partial Accepted (90/10) |
| 11 | `PROD-20261126194114-4656` | `IN_PROGRESS` | 10 | 0 | 0 | Yes | 10 | Phase 7 Overproduction Block & Phase 12 Restart |
| 12 | `PROD-20261126194120-4703` | `PLANNED` | 50,000 | 0 | 0 | No | — | Phase 12 Insufficient RM Approval Rejection |

### Sales Deliveries (6 Persisted)
`DEL-20261126193900-9318` (S1), `DEL-20261126193902-7179` (S2), `DEL-20261126193905-2635` (S3), `DEL-20261126194116-2255` (P8 Partial), `DEL-20261126194116-5351` (P8 Complete), `DEL-20261126194119-5513` (P12 Concurrent Dispatch).
