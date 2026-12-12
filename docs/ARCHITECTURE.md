# Manufacturing ERP — System Architecture & Database Design

## 1. Layered Modular Package Architecture

Base package: `com.erp`

```text
com.erp
├── ErpApplication.java
├── config/               # JPA Auditing, OpenAPI/Swagger JWT config, CORS config
├── security/             # Spring Security 6 filter chain, JWT service, UserDetails, RBAC handlers
├── exception/            # Domain exceptions + @RestControllerAdvice GlobalExceptionHandler
├── common/
│   ├── dto/              # ApiResponse<T>, PageResponse<T>
│   ├── entity/           # BaseAuditEntity (createdAt, updatedAt)
│   ├── enums/            # Domain status & type enums
│   └── utils/            # DocumentNumberGenerator, PaginationUtils
├── auth/                 # Login, admin registration, token-version logout, password reset
├── role/                 # Role catalog
├── user/                 # User accounts & role assignments
├── category/             # Product categories (soft delete)
├── unit/                 # Units of measure (soft delete)
├── product/              # Raw materials & finished goods (soft delete)
├── customer/             # Customer directory (soft delete)
├── supplier/             # Supplier directory (soft delete)
├── employee/             # Employee directory (soft delete)
├── warehouse/            # Physical warehouses (soft delete)
├── stocktransaction/     # Immutable stock movement ledger (@Immutable)
├── inventory/            # Multi-warehouse stock engine with locking & reservations
├── bom/                  # Versioned Bill of Materials & wastage calculator
├── purchase/             # Purchase orders & idempotent goods receipts (GRN)
├── sales/                # Sales orders, stock reservations, & idempotent deliveries
├── production/           # Production orders, material issuance, consumption, & status history
└── dashboard/            # Executive KPI dashboard & analytical reports
```

### Architectural Principles
1. **Strict DTO Isolation**: JPA entities are never returned or accepted directly in REST controllers.
2. **Constructor Injection**: All beans use `@RequiredArgsConstructor` constructor injection.
3. **Thin Controllers, Rich Services**: Controllers handle HTTP binding, validation (`@Valid`), and RBAC (`@PreAuthorize`); services enforce domain invariants and transaction boundaries.
4. **Immutable Audit History**: `stock_transactions`, `goods_receipts`, `sales_deliveries`, and `production_status_history` are append-only with `ON DELETE RESTRICT` foreign keys.

---

## 2. Database ER Diagram (`manufacturing_erp`)

```mermaid
erDiagram
    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned_to
    users ||--o{ password_reset_tokens : requests

    categories ||--o{ products : classifies
    units ||--o{ products : measures

    products ||--o{ inventories : stocked_in
    warehouses ||--o{ inventories : holds
    products ||--o{ stock_transactions : tracks
    warehouses ||--o{ stock_transactions : records
    users ||--o{ stock_transactions : performed_by

    products ||--o{ boms : finished_product
    boms ||--o{ bom_items : defines
    products ||--o{ bom_items : raw_material
    units ||--o{ bom_items : measured_in

    suppliers ||--o{ purchase_orders : supplies
    users ||--o{ purchase_orders : created_or_approved
    purchase_orders ||--o{ purchase_order_items : contains
    products ||--o{ purchase_order_items : ordered
    purchase_orders ||--o{ goods_receipts : fulfilled_by
    warehouses ||--o{ goods_receipts : received_into
    goods_receipts ||--o{ goods_receipt_items : details
    purchase_order_items ||--o{ goods_receipt_items : fulfills

    customers ||--o{ sales_orders : places
    warehouses ||--o{ sales_orders : fulfilled_from
    users ||--o{ sales_orders : created_or_confirmed
    sales_orders ||--o{ sales_order_items : contains
    products ||--o{ sales_order_items : sold
    sales_orders ||--o{ sales_deliveries : fulfilled_by
    sales_deliveries ||--o{ sales_delivery_items : details
    sales_order_items ||--o{ sales_delivery_items : fulfills

    products ||--o{ production_orders : manufactures
    boms ||--o{ production_orders : uses_version
    warehouses ||--o{ production_orders : operates_in
    production_orders ||--o{ production_materials : consumes
    products ||--o{ production_materials : raw_material
    production_orders ||--o{ production_status_history : audits
```

---

## 3. Complete Entity Relationship List

| Entity | Table | Key Relationships |
|---|---|---|
| `Role` | `roles` | Many-to-Many with `User` via `user_roles` |
| `User` | `users` | Many-to-Many `Role`; referenced by `created_by`, `approved_by`, `received_by`, `delivered_by`, `changed_by` |
| `PasswordResetToken` | `password_reset_tokens` | Many-to-One `User` |
| `Category` | `categories` | One-to-Many `Product` |
| `Unit` | `units` | One-to-Many `Product`, `BomItem`, `ProductionMaterial` |
| `Product` | `products` | Many-to-One `Category`, `Unit`; referenced by `Inventory`, `StockTransaction`, `Bom`, `BomItem`, PO/SO/Production items |
| `Customer` | `customers` | One-to-Many `SalesOrder` |
| `Supplier` | `suppliers` | One-to-Many `PurchaseOrder` |
| `Employee` | `employees` | Standalone HR directory |
| `Warehouse` | `warehouses` | One-to-Many `Inventory`, `StockTransaction`, `GoodsReceipt`, `SalesOrder`, `SalesDelivery`, `ProductionOrder` |
| `Inventory` | `inventories` | Unique `(product_id, warehouse_id)`; `@Version` optimistic locking + pessimistic write locks |
| `StockTransaction` | `stock_transactions` | Immutable (`@Immutable`) ledger linked to `Product`, `Warehouse`, `User` |
| `Bom` | `boms` | Many-to-One finished `Product`; Unique `(finished_product_id, version)`; One-to-Many `BomItem` |
| `BomItem` | `bom_items` | Many-to-One `Bom`, raw material `Product`, `Unit`; Unique `(bom_id, raw_material_id)` |
| `PurchaseOrder` | `purchase_orders` | Many-to-One `Supplier`, `User` (creator/approver); One-to-Many `PurchaseOrderItem` |
| `PurchaseOrderItem` | `purchase_order_items` | Many-to-One `PurchaseOrder`, `Product` |
| `GoodsReceipt` | `goods_receipts` | Many-to-One `PurchaseOrder`, `Warehouse`, `User`; Unique `idempotency_key`; One-to-Many `GoodsReceiptItem` |
| `GoodsReceiptItem` | `goods_receipt_items` | Many-to-One `GoodsReceipt`, `PurchaseOrderItem`, `Product` |
| `SalesOrder` | `sales_orders` | Many-to-One `Customer`, `Warehouse`, `User`; One-to-Many `SalesOrderItem` |
| `SalesOrderItem` | `sales_order_items` | Many-to-One `SalesOrder`, `Product` |
| `SalesDelivery` | `sales_deliveries` | Many-to-One `SalesOrder`, `Warehouse`, `User`; Unique `idempotency_key`; One-to-Many `SalesDeliveryItem` |
| `SalesDeliveryItem` | `sales_delivery_items` | Many-to-One `SalesDelivery`, `SalesOrderItem`, `Product` |
| `ProductionOrder` | `production_orders` | Many-to-One finished `Product`, `Bom`, `Warehouse`, `User`; One-to-Many `ProductionMaterial`, `ProductionStatusHistory` |
| `ProductionMaterial` | `production_materials` | Many-to-One `ProductionOrder`, raw material `Product`, `Unit` |
| `ProductionStatusHistory` | `production_status_history` | Many-to-One `ProductionOrder`, `User` |

---

## 4. Transactional Integrity & Concurrency Design

1. **Pessimistic + Optimistic Locking**:
   - All stock mutations acquire `LockModeType.PESSIMISTIC_WRITE` on the `(product_id, warehouse_id)` row in `inventories` AND maintain a `@Version` column.
   - Multi-row mutations (warehouse transfers, sales confirmations/deliveries, production material issuance) sort target IDs deterministically before acquiring row locks to eliminate lock-order deadlocks.
2. **Database-Level Guardrails**:
   - `inventories` includes a MySQL `CHECK (quantity_on_hand >= 0 AND reserved_quantity >= 0 AND available_quantity >= 0)` constraint as a last line of defense against negative stock.
3. **Atomic Ledger Recording**:
   - `StockTransactionService.record(...)` runs with `Propagation.MANDATORY`, guaranteeing a stock transaction can never be recorded outside an active inventory mutation transaction — both succeed or roll back together.
4. **Idempotency & Duplicate Prevention**:
   - Goods receipts and sales deliveries lock the parent order row (`PESSIMISTIC_WRITE`), validate pending quantities, and support an optional unique `idempotencyKey`.
   - Production orders enforce `materialsIssued` and status guards under row lock so raw materials cannot be issued twice and finished goods cannot be credited twice.
5. **Stateless Token Revocation**:
   - Each `User` stores a `token_version` embedded in every issued JWT (`tv` claim). Calling `/auth/logout`, `/auth/change-password`, `/auth/reset-password`, or deactivating a user increments `token_version`, instantaneously invalidating all previously issued tokens without server-side session storage.
