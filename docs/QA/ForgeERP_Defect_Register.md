# ForgeERP QA Defect Register

- **Execution Identifier:** `FORGE-QA-20261126-001`
- **Total Defects Logged:** **11**
- **Severity Distribution:**
  - **Critical:** 2 (`DEF-002`, `DEF-004`)
  - **High:** 2 (`DEF-003`, `DEF-005`)
  - **Medium:** 4 (`DEF-001`, `DEF-006`, `DEF-009`, `DEF-010`)
  - **Low:** 3 (`DEF-007`, `DEF-008`, `DEF-011`)

> **Audit Policy Notice:** Per QA audit rules, no application business logic was modified during testing to artificially pass test cases. All defects remain honestly logged as `Open` pending authorized implementation scope and regression verification.

## Defect Summary Table
| Defect ID | Severity | Module | Summary | Status | Linked TCs |
|---|---|---|---|---|---|
| **DEF-001** | **Medium** | Roles & RBAC | Missing dedicated INVENTORY / STORE KEEPER role | Open | `TC-P1-001` |
| **DEF-002** | **Critical** | Sales -> Production Planning | No automatic Production Request generation, Sales-to-Production linkage, or Manager notification on stock shortage | Open | `TC-P4-S2-002, TC-P4-S3-001, TC-P7-C3` |
| **DEF-003** | **High** | Production Approval Workflow | Missing Manager Rejection (with mandatory reason) and Modification-Request workflows for Production Orders | Open | `TC-P5-C2, TC-P5-C3, TC-P11-UI-003` |
| **DEF-004** | **Critical** | Production Completion Governance | Production users can self-complete batches and directly credit finished goods inventory without Manager Completion Report approval | Open | `TC-P6-NEG-007, TC-P7-C1, TC-P7-C2` |
| **DEF-005** | **High** | Warehouse & Dispatch | Partial dispatch is permitted (violating "ALL PRODUCTS MUST BE DISPATCHED TOGETHER"), no Dispatch Authorization entity, and final SO status is DELIVERED instead of COMPLETED | Open | `TC-P8-C3` |
| **DEF-006** | **Medium** | Database Audit & Persistence | No centralized audit_logs, user_activity_logs, or stock_reservations ledger tables, and no updated_by user column on entities | Open | `TC-P10-DB-003` |
| **DEF-007** | **Low** | Sales Order Idempotency | POST /api/v1/sales lacks idempotency key support, permitting duplicate DRAFT Sales Order creation on retries | Open | `TC-P12-EDGE-001` |
| **DEF-008** | **Low** | Performance / Query Efficiency | N+1 SQL query pattern in ProductionOrderService.toResponse(po, true) | Open | `TC-P13-PERF-001` |
| **DEF-009** | **Medium** | API Error Handling | Unmapped REST endpoints return HTTP 500 Internal Server Error instead of HTTP 404 Not Found | Open | `TC-P5-C2, TC-P12-ERR-500` |
| **DEF-010** | **Medium** | Frontend-Backend Integration (WAREHOUSE) | Loading /sales as WAREHOUSE user fires an unauthorized GET /api/v1/customers request returning HTTP 403 | Open | `TC-P11-UI-004` |
| **DEF-011** | **Low** | Frontend UX (Sales Order Form) | Sales Order quantity input steps by 0.0001 on arrow-key increment instead of integer/1 step | Open | `TC-P11-UI-002` |

---

## Detailed Defect Entries

### DEF-001 — [MEDIUM] Missing dedicated INVENTORY / STORE KEEPER role
- **Status:** Open
- **Module:** Roles & RBAC
- **Affected Modules:** `role, security, inventory, warehouse`
- **Linked Test Cases:** `TC-P1-001`
- **Root Cause:** RoleName enum and V2__seed_initial_data.sql define only 5 roles (ADMIN, MANAGER, SALES, PRODUCTION, WAREHOUSE). No INVENTORY or STORE_KEEPER role is implemented.
- **Business Impact:** Prevents strict separation of duties between Store/Inventory controllers and Warehouse dispatch staff.
- **Recommended Fix:** Add RoleName.INVENTORY (or STORE_KEEPER) via Flyway migration and assign stock adjustment, GRN, and inventory reconciliation permissions separately from outbound dispatch.

### DEF-002 — [CRITICAL] No automatic Production Request generation, Sales-to-Production linkage, or Manager notification on stock shortage
- **Status:** Open
- **Module:** Sales -> Production Planning
- **Affected Modules:** `sales, production, notification`
- **Linked Test Cases:** `TC-P4-S2-002, TC-P4-S3-001, TC-P7-C3`
- **Root Cause:** SalesOrderService.confirm() calls inventoryService.reserveAvailableUpTo() to reserve partial/zero stock, but never calculates shortages (e.g., 60 units in Scenario 2, 120 units in Scenario 3, or 10 rejected units in Phase 7 Case 3), creates no ProductionRequest record, and sends no Manager approval notification.
- **Business Impact:** Backordered customer sales orders sit unfulfilled without triggering manufacturing planning or alerting operations managers; shortages must be manually tracked outside the system.
- **Recommended Fix:** Create a production_requests table referencing sales_order_id and sales_order_item_id; compute shortages automatically upon Sales Order confirmation and partial-rejection completion, persist PENDING requests, and notify MANAGER/ADMIN roles.

### DEF-003 — [HIGH] Missing Manager Rejection (with mandatory reason) and Modification-Request workflows for Production Orders
- **Status:** Open
- **Module:** Production Approval Workflow
- **Affected Modules:** `production, notification, ERP_Frontend (ProductionPage.jsx)`
- **Linked Test Cases:** `TC-P5-C2, TC-P5-C3, TC-P11-UI-003`
- **Root Cause:** ProductionOrderStatus enum supports only DRAFT, PLANNED, APPROVED, IN_PROGRESS, COMPLETED, CANCELLED. There is no REJECTED or MODIFICATION_REQUESTED status, no mandatory rejection reason DTO, no PUT edit endpoint for revising rejected/modification-requested orders, and no corresponding UI controls.
- **Business Impact:** Managers cannot formally reject production plans with auditable justification or request quantity/BOM modifications prior to re-approval.
- **Recommended Fix:** Add REJECTED and MODIFICATION_REQUESTED statuses, reject/request-modification endpoints requiring a non-blank reason, revision endpoint returning order to PENDING_APPROVAL, and Manager notification/UI actions.

### DEF-004 — [CRITICAL] Production users can self-complete batches and directly credit finished goods inventory without Manager Completion Report approval
- **Status:** Open
- **Module:** Production Completion Governance
- **Affected Modules:** `production, inventory, sales, notification, ERP_Frontend (ProductionPage.jsx)`
- **Linked Test Cases:** `TC-P6-NEG-007, TC-P7-C1, TC-P7-C2`
- **Root Cause:** ProductionOrderController.complete() authorizes ROLE_PRODUCTION and immediately transitions status to COMPLETED while invoking inventoryService.addStock(). No ProductionCompletionReport entity, Manager approval/rejection gate, or post-completion sales order re-evaluation exists.
- **Business Impact:** Critical internal control gap: shop-floor production users can push unverified finished goods directly into sellable warehouse inventory without QC/Manager sign-off.
- **Recommended Fix:** Introduce production_completion_reports table and PENDING_COMPLETION_APPROVAL status. Restrict /complete to submit a completion report; move inventoryService.addStock() and Sales Order readiness check exclusively to a MANAGER/ADMIN approval endpoint.

### DEF-005 — [HIGH] Partial dispatch is permitted (violating "ALL PRODUCTS MUST BE DISPATCHED TOGETHER"), no Dispatch Authorization entity, and final SO status is DELIVERED instead of COMPLETED
- **Status:** Open
- **Module:** Warehouse & Dispatch
- **Affected Modules:** `sales, warehouse, inventory`
- **Linked Test Cases:** `TC-P8-C3`
- **Root Cause:** SalesOrderService.deliver() permits delivering a subset of items/quantities (transitioning SO to PARTIALLY_DELIVERED) rather than blocking partial shipments. No DispatchAuthorization / DispatchOrder (PICKED -> PACKED -> DISPATCHED) workflow exists, and SalesOrderStatus terminates at DELIVERED.
- **Business Impact:** Warehouse operators can split shipments and dispatch incomplete orders while other ordered SKUs are still in production or out of stock, violating consolidated-dispatch policy.
- **Recommended Fix:** Add a dispatch_orders table authorized only when 100% of SO line items are reserved; enforce full-order line matching in deliver() (reject partial payloads with HTTP 400/409); add COMPLETED terminal status if required by business nomenclature.

### DEF-006 — [MEDIUM] No centralized audit_logs, user_activity_logs, or stock_reservations ledger tables, and no updated_by user column on entities
- **Status:** Open
- **Module:** Database Audit & Persistence
- **Affected Modules:** `common, inventory, sales, production`
- **Linked Test Cases:** `TC-P10-DB-003`
- **Root Cause:** BaseAuditEntity only records created_at and updated_at timestamps without @LastModifiedBy (updated_by). Stock reservations are stored as mutable numeric counters rather than an append-only reservation history table, and failed/rejected business attempts have no centralized audit log.
- **Business Impact:** Limits forensic traceability for enterprise compliance audits (cannot identify who last edited master records or trace historical reservation holds/releases).
- **Recommended Fix:** Add updated_by FK via Spring Data JPA AuditorAware, create append-only stock_reservations and audit_logs tables via Flyway migration V5.

### DEF-007 — [LOW] POST /api/v1/sales lacks idempotency key support, permitting duplicate DRAFT Sales Order creation on retries
- **Status:** Open
- **Module:** Sales Order Idempotency
- **Affected Modules:** `sales`
- **Linked Test Cases:** `TC-P12-EDGE-001`
- **Root Cause:** SalesOrderRequest and sales_orders table do not include an optional unique idempotency_key (unlike GoodsReceipt and SalesDelivery which enforce idempotency_key uniqueness).
- **Business Impact:** Network retries or accidental double-clicks create duplicate DRAFT sales orders for the same customer request.
- **Recommended Fix:** Add optional unique idempotency_key to sales_orders and check existsByIdempotencyKey() in SalesOrderService.create().

### DEF-008 — [LOW] N+1 SQL query pattern in ProductionOrderService.toResponse(po, true)
- **Status:** Open
- **Module:** Performance / Query Efficiency
- **Affected Modules:** `production, inventory`
- **Linked Test Cases:** `TC-P13-PERF-001`
- **Root Cause:** ProductionOrderService.toResponse() loops through all ProductionMaterial rows and calls inventoryService.getAvailableQuantity(materialId, warehouseId) individually per item.
- **Business Impact:** Database round-trips scale linearly with BOM component count on every production order detail view (measured avg 246.64ms even on small QA dataset).
- **Recommended Fix:** Batch-load inventories via InventoryRepository.findByWarehouseIdAndProductIdIn(warehouseId, materialIds) in a single query.

### DEF-009 — [MEDIUM] Unmapped REST endpoints return HTTP 500 Internal Server Error instead of HTTP 404 Not Found
- **Status:** Open
- **Module:** API Error Handling
- **Affected Modules:** `exception`
- **Linked Test Cases:** `TC-P5-C2, TC-P12-ERR-500`
- **Root Cause:** GlobalExceptionHandler does not define an @ExceptionHandler for Spring Boot 3.2+ NoResourceFoundException; unmatched paths fall through to handleUnexpectedException(Exception) returning 500.
- **Business Impact:** Client integrations, monitoring alerts, and security scanners misinterpret 404 mistyped paths as server crashes (5xx), inflating error budgets and obscuring real outages.
- **Recommended Fix:** Add @ExceptionHandler(NoResourceFoundException.class) in GlobalExceptionHandler returning HttpStatus.NOT_FOUND (404).

### DEF-010 — [MEDIUM] Loading /sales as WAREHOUSE user fires an unauthorized GET /api/v1/customers request returning HTTP 403
- **Status:** Open
- **Module:** Frontend-Backend Integration (WAREHOUSE)
- **Affected Modules:** `ERP_Frontend (SalesPage.jsx), customer`
- **Linked Test Cases:** `TC-P11-UI-004`
- **Root Cause:** SalesPage.jsx invokes loadLookups() unconditionally in useEffect on mount, calling customersApi.list(), even when canCreate is false (WAREHOUSE role has no read permission on CustomerController).
- **Business Impact:** Generates noisy HTTP 403 network/console errors on every Warehouse visit to the Sales & Delivery page.
- **Recommended Fix:** Guard customersApi.list() inside loadLookups() behind if (canCreate) so WAREHOUSE users do not request customer dropdown data.

### DEF-011 — [LOW] Sales Order quantity input steps by 0.0001 on arrow-key increment instead of integer/1 step
- **Status:** Open
- **Module:** Frontend UX (Sales Order Form)
- **Affected Modules:** `ERP_Frontend (SalesPage.jsx)`
- **Linked Test Cases:** `TC-P11-UI-002`
- **Root Cause:** SalesPage.jsx line 522 sets <input type="number" step="0.0001" min="0.0001" /> for discrete finished goods (PIECE units).
- **Business Impact:** Minor usability friction when Sales reps use keyboard arrows or spin buttons to adjust discrete product quantities.
- **Recommended Fix:** Use step="1" for PIECE unit products or step="any" with explicit numeric formatting.

