# ForgeERP Database Persistence & Audit Verification Report

- **Execution Identifier:** `FORGE-QA-20261126-001`
- **Database Engine:** MySQL `8.0.46` (InnoDB) — Schema `manufacturing_erp`
- **Flyway Schema Version:** `4` (`V1`–`V4` validated & applied, `success = 1`)
- **Total Tables:** 28 (27 application tables + `flyway_schema_history`)
- **Constraints Audited:** 44 Foreign Keys, 1 MySQL `CHECK` constraint (`chk_inventory_non_negative`), 17 `UNIQUE` indexes.

## 1. Automated Direct-MySQL Invariant Audit Results (Post-Execution)

Every single financial, inventory, ledger, reservation, and actor-attribution invariant was verified directly via SQL against `manufacturing_erp` after all API, concurrency, restart, and browser UI tests completed:

| Invariant Check | SQL Validation Rule | Violations Found | Verdict |
|---|---|---|---|
| **Inventory Availability Formula** | `ABS((quantity_on_hand - reserved_quantity) - available_quantity) > 0.0001` | **0** | PASS |
| **Non-Negative Stock Balances** | `quantity_on_hand < 0 OR reserved_quantity < 0 OR available_quantity < 0` | **0** | PASS |
| **Stock Ledger Mathematical Integrity** | `ABS((previous_stock + quantity) - updated_stock) > 0.0001` | **0** | PASS |
| **Reservation Sync (Inventory vs Active SO Items)** | `ABS(inventories.reserved_quantity - SUM(active sales_order_items.reserved_quantity)) > 0.0001` | **0** | PASS |
| **Stock Transaction Actor Attribution** | `stock_transactions.created_by IS NULL` | **0** | PASS |
| **Sales Order Creator Attribution** | `sales_orders.created_by IS NULL` | **0** | PASS |
| **Confirmed SO Actor Attribution** | `status IN ('CONFIRMED','PARTIALLY_DELIVERED','DELIVERED') AND confirmed_by IS NULL` | **0** | PASS |
| **Deleted SO Reviewer Attribution** | `status = 'DELETED' AND delete_reviewed_by IS NULL` | **0** | PASS |
| **Production Order Creator Attribution** | `production_orders.created_by IS NULL` | **0** | PASS |
| **Approved Production Actor Attribution** | `status IN ('APPROVED','IN_PROGRESS','COMPLETED') AND approved_by IS NULL` | **0** | PASS |

## 2. Final QA Warehouse Inventory Balances (Exact Reconciliation)

| Warehouse | Product | Type | On Hand | Reserved | Available | Mathematical Verification |
|---|---|---|---:|---:|---:|---|
| `WH-QA-S1-001` | `FG-QA-A-001` | FG | 80.0000 | 0.0000 | 80.0000 | `100 - 20 (S1 dispatch) = 80` |
| `WH-QA-S1-001` | `FG-QA-B-001` | FG | 70.0000 | 0.0000 | 70.0000 | `100 - 30 (S1 dispatch) = 70` |
| `WH-QA-S1-001` | `FG-QA-C-001` | FG | 90.0000 | 0.0000 | 90.0000 | `100 - 10 (S1 dispatch) = 90` |
| `WH-QA-S2-001` | `FG-QA-A/B/C` | FG | 0.0000 | 0.0000 | 0.0000 | `100-100=0; (20+30)-50=0; (10+30)-40=0` |
| `WH-QA-S2-001` | `RM-QA-002/003/004` | RM | 1940 / 1940 / 1970 | 0.0000 | 1940 / 1940 / 1970 | `2000 - (30*2 RM2); 2000 - (30+30 RM3); 2000 - 30 RM4` |
| `WH-QA-S3-001` | `FG-QA-A/B/C` | FG | 0.0000 | 0.0000 | 0.0000 | `(0+50)-50=0; (0+40)-40=0; (0+30)-30=0` |
| `WH-QA-S3-001` | `RM-QA-001..005` | RM | 1950 / 1870 / 1930 / 1970 / 1950 | 0.0000 | 1950 / 1870 / 1930 / 1970 / 1950 | Exact BOM consumption for A(50)+B(40)+C(30) |
| `WH-QA-OPS-001` | `FG-QA-A-001` | FG | 108.0000 | 3.0000 | 105.0000 | `100 + 18 (P6) - 10 (ConcDel) = 108; 3 reserved by SO-22; UI SO-24 released` |
| `WH-QA-OPS-001` | `FG-QA-B-001` | FG | 90.0000 | 0.0000 | 90.0000 | `100 - 10 (P8 Complete) = 90` |
| `WH-QA-OPS-001` | `FG-QA-C-001` | FG | 90.0000 | 0.0000 | 90.0000 | `100 + 10 - 5 - 15 (Transfer to ALT) = 90` |
| `WH-QA-OPS-001` | `FG-QA-D-001` | FG | 190.0000 | 0.0000 | 190.0000 | `100 + 90 (P7 Accepted; 10 rejected excluded) = 190` |
| `WH-QA-OPS-001` | `FG-QA-E-001` | FG | 50.0000 | 50.0000 | 0.0000 | `Concurrent Race: SO-16 reserved 40 + SO-17 reserved 10 = 50` |
| `WH-QA-ALT-001` | `FG-QA-A-001` | FG | 19.0000 | 19.0000 | 0.0000 | Short-by-1 test preserved intact |
| `WH-QA-ALT-001` | `FG-QA-B-001` | FG | 0.0000 | 0.0000 | 0.0000 | Deducted during partial dispatch test (`DEF-005`) |
| `WH-QA-ALT-001` | `FG-QA-C-001` | FG | 15.0000 | 0.0000 | 15.0000 | Received via inter-warehouse transfer from OPS |

## 3. Rollback, Concurrency & Hard Restart Persistence Verification
1. **Atomic Transaction Rollback (`TC-P8-C2`):** Multi-line delivery of SO-13 (`A=20` short by 1, `B=20` in stock) threw `InsufficientStockException` (`409`) and rolled back the entire transaction — `0` `sales_deliveries` rows inserted and `B` remained untouched at `20.0000`.
2. **Pessimistic Row Locking (`TC-P5-C6`, `TC-P9-CONC-001`, `TC-P12-EDGE-016`):**
   - Concurrent 2-SO reservation race on 50 units of Product E (`40 + 40`) serialized via `SELECT ... FOR UPDATE`: SO-16 reserved `40`, SO-17 reserved `10`, `reserved_quantity = 50`, `available_quantity = 0`.
   - Concurrent dual-manager production approval (`PROD-8`): `1` succeeded (`200`), `1` failed (`400`), `1` `APPROVED` row in `production_status_history`.
   - Concurrent dual-dispatch on `SO-20`: `1` succeeded (`200`), `1` failed (`400`), exactly `1` `sales_deliveries` row, stock deducted once (`-10`).
3. **Hard JVM Restart Persistence (`TC-P12-EDGE-018-019`):** Killing and restarting Spring Boot JVM on port `8081` preserved `SO-22` (`CONFIRMED`, `delete_request_status = PENDING`, pending Manager notification) and `PROD-11` (`IN_PROGRESS`, `materials_issued = 1`, 3 history entries) with zero data loss.

## 4. Schema Gaps vs. Enterprise Audit Specification (`DEF-002`, `DEF-004`, `DEF-005`, `DEF-006`)
The following target enterprise tables/columns do **not** exist in Flyway `V1`–`V4`:
- `production_requests` (linked to `sales_orders`)
- `production_completion_reports` & completion approval records
- `dispatch_orders` / `dispatch_items` (separate from `sales_deliveries`)
- `stock_reservations` (append-only reservation ledger; currently stored inline on `inventories` & `sales_order_items`)
- `audit_logs` / `user_activity_logs` & `updated_by` column on `BaseAuditEntity`
