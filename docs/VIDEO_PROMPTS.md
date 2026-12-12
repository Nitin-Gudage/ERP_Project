# Manufacturing ERP (ForgeERP) — Multi-Perspective Video Creation Prompts

Use these ready-to-copy prompts with AI video generators, explainer tools, or voiceover/storyboard platforms (e.g., Veo, Runway, HeyGen, Synthesia, InVideo, NotebookLM Video Overview, or screen-recording narrations) to generate a complete video series explaining **ForgeERP** (Spring Boot + MySQL 8 Backend & React JS + Tailwind CSS Frontend) from every business, role, and technical perspective.

---

## Global Visual & Style Direction (Optional Prefix for Any Prompt)

> **Style**: Clean modern SaaS product explainer + architectural motion graphics. Color palette: Slate-900 dark sidebar, crisp white cards, Indigo-600 primary highlights, Emerald-600 for positive stock/approvals, Amber-600 for pending/reserved stock, Rose-600 for shortages/rejections. Smooth UI transitions, animated data flow arrows, clear floating callout badges, calm confident studio voiceover, 16:9 widescreen, 1080p.

---

## Perspective 1: Executive & End-to-End Business Workflow Overview

**Audience**: Founders, clients, stakeholders, portfolio reviewers  
**Suggested Length**: 2–3 minutes

### Copy-Paste Video Prompt

```text
Create a 2.5-minute modern SaaS explainer video introducing "ForgeERP", a full-stack Manufacturing ERP System built with Spring Boot, MySQL 8, and React JS with Tailwind CSS.

Visual Style: Clean enterprise motion graphics blended with crisp web dashboard UI mockups (slate-900 sidebar, indigo accents, emerald/amber/rose status pills). Smooth animated flowcharts connecting each department.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:25) — The Problem & Solution
- Visual: Split screen showing messy spreadsheets and stockouts on the left transforming into the sleek ForgeERP Executive Dashboard on the right showing Inventory Value, Low Stock Alerts, Pending Orders, and Active Production.
- Voiceover Explanation: "Manufacturing businesses struggle when purchasing, warehouse stock, production floors, and sales teams operate in disconnected spreadsheets. ForgeERP unifies the entire factory lifecycle into one transactional system where every material movement is tracked automatically."

Scene 2 (0:25-0:55) — Procurement & Raw Material Intake
- Visual: Animated flow from Supplier → Purchase Order (DRAFT → APPROVED) → Goods Receipt Note (GRN) → Warehouse Inventory. Show 100 KG Wood, 500 Screws, and 20 Litres of Paint arriving into Main Plant Warehouse with green PURCHASE_IN badges.
- Voiceover Explanation: "Everything starts with suppliers. Teams raise Purchase Orders, managers approve them, and warehouse staff receive materials—either partially or in full. Only when goods physically arrive does inventory increase, automatically creating an immutable stock ledger record."

Scene 3 (0:55-1:35) — Bill of Materials (BOM) & Production Floor
- Visual: Animated recipe card for "Solid Wood Table" showing 1 Table = 5 KG Wood + 20 Screws + 1 Litre Paint. Scale multiplier animates x10 Tables = 50 KG Wood, 200 Screws, 10 Litres Paint. Show raw materials deducting (PRODUCTION_OUT) and 9 accepted Tables entering Finished Goods stock (PRODUCTION_IN), while 1 rejected Table is logged separately and excluded from sellable inventory.
- Voiceover Explanation: "Next is the heart of the ERP: the Bill of Materials and Production engine. When creating a production order for 10 Tables, ForgeERP automatically loads the active BOM, calculates exact raw materials including wastage, verifies warehouse availability, and issues stock. On completion, only quality-approved units enter finished goods inventory—rejected units are tracked for quality control without inflating sellable stock."

Scene 4 (1:35-2:05) — Sales, Stock Reservation & Delivery
- Visual: Customer places a Sales Order for 5 Tables. On clicking "Confirm", show Inventory bar splitting: On Hand = 9, Reserved = 5, Available = 4. Then show partial delivery (3 Tables) and final delivery (2 Tables) reducing both On Hand and Reserved stock with SALES_OUT badges.
- Voiceover Explanation: "When a customer orders 5 Tables, confirming the Sales Order atomically reserves stock so sales teams never oversell. As deliveries ship—partially or in full—both reserved and on-hand stock decrease automatically."

Scene 5 (2:05-2:30) — Real-Time Visibility & Closing
- Visual: Zoom out to the Dashboard Summary and 9 analytical reports with a CSV export animation and the 5 role badges (ADMIN, MANAGER, SALES, PRODUCTION, WAREHOUSE).
- Voiceover Explanation: "Every purchase, production batch, transfer, and delivery feeds live KPIs, low-stock alerts, and nine exportable reports—secured by role-based access control. ForgeERP turns complex factory operations into one accurate source of truth."
```

---

## Perspective 2: System Administrator (`ADMIN`) Perspective

**Audience**: IT Administrators, Security Reviewers  
**Suggested Length**: 90 seconds

### Copy-Paste Video Prompt

```text
Create a 90-second product walkthrough video explaining ForgeERP from the System Administrator (ADMIN) perspective, focusing on security, authentication, role-based access control, and master data governance.

Visual Style: Clean SaaS UI walkthrough with animated security shields, JWT token flow diagrams, and role permission matrices.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:25) — JWT Login & Stateless Security
- Visual: ForgeERP dark-gradient login screen. User signs in as Admin. Show an animated JWT Bearer token carrying username, roles, and a "tokenVersion" counter passing through the Spring Security filter chain.
- Voiceover Explanation: "As System Administrator, security starts with stateless JWT authentication backed by BCrypt password hashing. Every token embeds the user's roles and a database-backed token version."

Scene 2 (0:25-0:50) — User Management & Instant Token Revocation
- Visual: Navigate to the "Users & Roles" page. Admin registers a new Warehouse user and assigns roles from five presets: ADMIN, MANAGER, SALES, PRODUCTION, and WAREHOUSE. Show an animation of "Logout" and "Deactivate User" incrementing tokenVersion and instantly blocking old tokens with HTTP 401.
- Voiceover Explanation: "Only Admins can register new users and assign operational roles. If an employee changes their password, logs out, or is deactivated, ForgeERP increments their token version—instantly revoking every active session without needing server-side session storage."

Scene 3 (0:50-1:15) — Master Data & Soft Deletion
- Visual: Quick tour across the Master Data tabs: Products (RAW_MATERIAL vs FINISHED_GOOD), Categories, Units (KG, PIECE, LITRE), Customers, Suppliers, and Employees. Highlight clicking "Deactivate" turning a badge from ACTIVE to INACTIVE while keeping linked historical orders intact.
- Voiceover Explanation: "Admins oversee foundational master data—products, units, categories, employees, suppliers, and customers—complete with search, filters, and GST validation. Deactivating a record uses soft deletion so historical purchase, sales, and production audits are never broken."

Scene 4 (1:15-1:30) — Closing Summary
- Visual: Role permission matrix showing least-privilege isolation (e.g., SALES user attempting to open /users gets HTTP 403 Forbidden).
- Voiceover Explanation: "With endpoint-level Spring Security enforcement and a role-aware React interface, every team member sees and executes only what their role permits."
```

---

## Perspective 3: Operations Manager (`MANAGER`) Perspective

**Audience**: Plant Managers, Operations Leads, Business Analysts  
**Suggested Length**: 90 seconds

### Copy-Paste Video Prompt

```text
Create a 90-second explainer video showing how an Operations Manager uses ForgeERP to govern approvals, control BOM versions, monitor plant health, and export management reports.

Visual Style: Executive analytics aesthetic—crisp KPI dashboards, approval checkmarks, BOM version history timelines, and report table animations.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:25) — Morning KPI & Low-Stock Check
- Visual: Manager opens the Executive Dashboard. Highlight cards: Total Inventory Value (₹13,300), Pending Purchase Orders, Pending Sales Orders, Active Production Orders, and the Low Stock Alerts table flagging items below minimum stock with shortage quantities in rose red.
- Voiceover Explanation: "An Operations Manager begins each day on the ForgeERP Dashboard. In one glance, they see total inventory valuation, pending procurement and fulfillment queues, active factory batches, and every product running below its minimum stock threshold."

Scene 2 (0:25-0:55) — Approvals & BOM Version Governance
- Visual: Show three approval cards sliding in: (1) Activating BOM v2 for Solid Wood Table while v1 automatically transitions to INACTIVE history, (2) Approving a PENDING Purchase Order, and (3) Approving a PLANNED Production Order after raw material availability passes verification.
- Voiceover Explanation: "Managers act as the operational checkpoint. They review and activate Bill of Materials versions—automatically archiving older versions without losing production history. They approve purchase orders before goods can be received, and approve production orders only after the system verifies sufficient raw material availability."

Scene 3 (0:55-1:30) — 9 Analytical Reports & CSV Export
- Visual: Navigate to the Reports page. Quickly cycle through tabs: Warehouse Valuation, Product-Wise Stock, Purchases, Sales, Production, Raw Material Consumption (showing Planned vs. Actual Variance), and Stock Transactions. Show filtering by date range and clicking "Export CSV".
- Voiceover Explanation: "For financial and operational reviews, the Reports hub delivers nine specialized reports—from warehouse valuation to raw material consumption variance—complete with date-range filters and one-click CSV export."
```

---

## Perspective 4: Warehouse Operator (`WAREHOUSE`) Perspective

**Audience**: Warehouse Managers, Inventory Clerks, Logistics Staff  
**Suggested Length**: 2 minutes

### Copy-Paste Video Prompt

```text
Create a 2-minute instructional explainer video showing the Warehouse Operator perspective in ForgeERP—covering multi-warehouse stock, idempotent Goods Receiving, adjustments, deadlock-safe transfers, material issuance, and the immutable stock ledger.

Visual Style: Industrial logistics aesthetic blended with clean web UI screens. Highlight stock math clearly with animated counters: Quantity On Hand - Reserved = Available.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:25) — Multi-Warehouse Stock Architecture
- Visual: Show two warehouse cards ("WH-01 Main Plant" and "WH-02 Dispatch Hub"). Display the inventory table showing On Hand, Reserved, and Available columns separately per product per warehouse.
- Voiceover Explanation: "ForgeERP tracks inventory independently for every product in every warehouse. Available stock is always calculated strictly as Quantity On Hand minus Reserved Quantity, and both application logic and database constraints make negative inventory impossible."

Scene 2 (0:25-0:55) — Receiving Purchased Goods (Partial & Full GRN)
- Visual: Open an APPROVED Purchase Order for 100 KG Wood. Click "Receive Goods", select WH-01, enter 60 KG (PO turns PARTIALLY_RECEIVED). Try entering 50 KG more → red validation banner blocks over-receiving! Enter remaining 40 KG → PO turns RECEIVED. Highlight unique idempotency key preventing double submission.
- Voiceover Explanation: "When supplier shipments arrive, warehouse staff record a Goods Receipt Note against an approved Purchase Order. ForgeERP supports partial deliveries, blocks receiving more than the pending quantity, and uses idempotency keys plus database locking to prevent duplicate receipts."

Scene 3 (0:55-1:25) — Adjustments, Transfers & Issuing to Production
- Visual: (1) Stock Adjustment modal deducting -1 KG damaged Wood with mandatory remarks. (2) Warehouse Transfer modal moving 2 Tables from WH-01 to WH-02—showing simultaneous STOCK_TRANSFER_OUT and STOCK_TRANSFER_IN entries. (3) Clicking "Issue Raw Materials" on an Approved Production Order.
- Voiceover Explanation: "Damaged stock is reconciled through audited Stock Adjustments, while moving goods between facilities uses atomic Warehouse Transfers that lock rows in deterministic order to eliminate deadlocks. Warehouse teams also issue raw materials directly to approved production batches."

Scene 4 (1:25-2:00) — Immutable Stock Transaction Ledger
- Visual: Open "Stock Transactions Ledger" showing timestamped rows for PURCHASE_IN, PRODUCTION_OUT, PRODUCTION_IN, SALES_OUT, STOCK_ADJUSTMENT, STOCK_TRANSFER_OUT, and STOCK_TRANSFER_IN with Previous Stock → Updated Stock and creator username. Show a lock icon signifying read-only immutability.
- Voiceover Explanation: "Every single movement generates an immutable Stock Transaction record capturing previous stock, quantity delta, updated stock, reference document, and user. Historical transactions can never be edited or deleted—giving your factory a 100% tamper-proof audit trail."
```

---

## Perspective 5: Production Supervisor (`PRODUCTION`) Perspective

**Audience**: Production Planners, Shop-Floor Supervisors, QC Leads  
**Suggested Length**: 2 minutes

### Copy-Paste Video Prompt

```text
Create a 2-minute step-by-step explainer video showing the Production Supervisor perspective in ForgeERP—from Bill of Materials creation to finished goods completion and quality control rejection handling.

Visual Style: Manufacturing floor workflow combined with clean ForgeERP Production Workspace UI, animated BOM math, and a visual status timeline.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:30) — Bill of Materials (BOM) & Requirement Calculator
- Visual: Open the BOM module. Build a recipe for "Solid Wood Table": 5 KG Wood, 20 Screws, 1 Litre Paint, plus optional wastage percentage. Show system rule callouts: only RAW_MATERIAL products allowed, no self-referencing, and BOMs used in production are locked from modification to preserve history. Open the Calculator modal for 10 Tables showing exact required quantities.
- Voiceover Explanation: "Production starts with a versioned Bill of Materials. Supervisors define each raw material component and wastage percentage per finished unit. Once activated, the BOM calculator computes exact requirements for any batch size, and historical BOMs used in past orders are permanently preserved."

Scene 2 (0:30-1:00) — Creating & Approving a Production Order
- Visual: Create a Production Order for 10 Solid Wood Tables in Main Plant Warehouse. ForgeERP automatically attaches the active BOM, calculates material needs (50 Wood, 200 Screws, 10 Paint), and displays a live availability table comparing required vs. warehouse stock with green "OK" or red "Shortage" badges.
- Voiceover Explanation: "When planning a batch, the supervisor simply chooses the finished product, warehouse, and target quantity. ForgeERP automatically loads the active BOM, computes material needs, and flags any raw material shortages before approval."

Scene 3 (1:00-1:30) — Material Issuance, Start & Actual Consumption
- Visual: Click "Issue Materials" (deducts 50 Wood, 200 Screws, 10 Paint with PRODUCTION_OUT transactions; clicking again is blocked to prevent double issuance). Click "Start Production" (status moves to IN_PROGRESS). Show the "Record Actual Consumption" modal logging actual floor usage vs. planned usage.
- Voiceover Explanation: "Once approved, raw materials are issued atomically from the warehouse—with strict guards preventing duplicate issuance. While production is in progress, supervisors can record actual material consumption separately from planned figures, automatically tracking variance and deducting any extra materials used."

Scene 4 (1:30-2:00) — Batch Completion, QC Rejections & Status History
- Visual: Open "Complete Production" modal. Enter Accepted = 9, Rejected = 1. Show Finished Goods inventory increasing by +9 (PRODUCTION_IN) while the 1 rejected unit is recorded for quality reporting and never added to sellable stock. Show the Status History audit trail: PLANNED → APPROVED → IN_PROGRESS → COMPLETED.
- Voiceover Explanation: "At batch completion, the supervisor records accepted and rejected outputs. Only accepted finished goods enter inventory, rejected units are excluded from sellable stock, duplicate completions are blocked, and every transition is preserved in the production status history."
```

---

## Perspective 6: Sales Executive (`SALES`) Perspective

**Audience**: Sales Representatives, Order Fulfillment Coordinators  
**Suggested Length**: 90 seconds

### Copy-Paste Video Prompt

```text
Create a 90-second explainer video demonstrating the Sales Executive workflow in ForgeERP—from customer onboarding and finished goods availability checks to stock reservations, partial deliveries, and cancellation releases.

Visual Style: Crisp CRM & order fulfillment UI walkthrough with clear visual stock bars showing On Hand, Reserved, and Available quantities updating in real time.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:20) — Customer & Stock Visibility
- Visual: Sales Rep creates a Customer with GSTIN validation, then checks the Inventory screen to verify 9 Solid Wood Tables are available in WH-01.
- Voiceover Explanation: "Sales executives manage customer accounts and have live visibility into finished goods availability across every warehouse before committing delivery dates."

Scene 2 (0:20-0:50) — Creating & Confirming a Sales Order (Atomic Reservation)
- Visual: Create a DRAFT Sales Order for 5 Tables at ₹2,500 each + 18% tax (live subtotal, tax, and grand total calculation). Click "Confirm Order". Animate the warehouse stock bar: On Hand stays 9, Reserved jumps from 0 → 5, Available drops from 9 → 4. Also show a quick side-callout: cancelling a CONFIRMED order immediately releases all 5 reserved units back to Available.
- Voiceover Explanation: "Sales orders start in Draft so pricing and quantities can be edited freely. Clicking Confirm checks live finished goods availability and atomically reserves stock in the warehouse—preventing overselling even under concurrent orders. If a confirmed order is cancelled before shipping, reserved stock is automatically released."

Scene 3 (0:50-1:30) — Partial & Full Deliveries
- Visual: Click "Deliver Products". Dispatch 3 Tables first (status turns PARTIALLY_DELIVERED; On Hand drops 9 → 6, Reserved drops 5 → 2, Available stays 4). Then dispatch the remaining 2 Tables (status turns DELIVERED; On Hand = 4, Reserved = 0, Available = 4). Show the Delivery History log and SALES_OUT stock transactions.
- Voiceover Explanation: "Deliveries support partial or full shipments with idempotency protection and strict guards against over-delivery. Each dispatch consumes reserved and on-hand stock together while logging a SALES_OUT ledger entry and full delivery history."
```

---

## Perspective 7: Software Architect & Developer Technical Deep-Dive

**Audience**: Software Engineers, Recruiters, Technical Interviewers, Students  
**Suggested Length**: 2.5–3 minutes

### Copy-Paste Video Prompt

```text
Create a 2.5-minute technical architecture video explaining how ForgeERP is engineered under the hood—covering the Spring Boot 3 modular backend, MySQL 8 Flyway schema, concurrency & transaction management, and React JS + Tailwind CSS frontend integration.

Visual Style: Clean developer-focused technical diagrams (mermaid-style ER diagrams, layered architecture stacks, lock-sequence diagrams, and brief code/Swagger UI callouts). Dark slate & indigo theme.

Scene-by-Scene Breakdown & Spoken Explanation:

Scene 1 (0:00-0:35) — Full-Stack Architecture & Modular Package Layout
- Visual: Diagram showing React 19 + Vite 6 + Tailwind CSS v4 frontend (separate repo ERP_Frontend) communicating via Axios JWT interceptors over REST (/api/v1) with Spring Boot 3.4.5 backend (ERP_Project) and MySQL 8 (manufacturing_erp). Show the 21 domain packages under com.erp with strict Controller → Service → Repository → Entity separation and DTO boundaries.
- Voiceover Explanation: "ForgeERP separates concerns cleanly across two standalone repositories: a JavaScript React and Tailwind CSS frontend and a modular Spring Boot 3 backend. Controllers remain thin, JPA entities are never exposed directly through APIs, all dependencies use constructor injection, and global exception handling returns a uniform JSON envelope."

Scene 2 (0:35-1:10) — Normalized MySQL 8 Database & Flyway Migrations
- Visual: Animated ER diagram of the 26 tables in manufacturing_erp. Highlight Flyway V1__init_schema.sql and V2__seed_initial_data.sql running with Hibernate ddl-auto=validate, DECIMAL(15,2) for money, DECIMAL(15,4) for quantities, ON DELETE RESTRICT on historical ledgers, and MySQL CHECK constraints blocking negative stock.
- Voiceover Explanation: "Schema evolution is versioned strictly with Flyway while Hibernate runs in validate mode. Financial figures use BigDecimal with exact precision, historical ledgers forbid cascade deletion, and database-level check constraints backstop inventory integrity."

Scene 3 (1:10-1:50) — Transaction Boundaries, Locking & Deadlock Prevention
- Visual: Sequence diagram of a concurrent stock transfer and sales order delivery inside @Transactional. Highlight PESSIMISTIC_WRITE row locks + @Version optimistic locking, deterministic ID sorting before locking multiple rows, Propagation.MANDATORY on StockTransactionService, and unique idempotency keys on Goods Receipts and Sales Deliveries.
- Voiceover Explanation: "Every inventory-mutating operation runs inside a database transaction combining pessimistic row locks with optimistic @Version columns. Multi-row updates—like warehouse transfers and BOM material issuance—sort entity IDs before locking to eliminate deadlocks. Stock ledger recording uses Propagation.MANDATORY so stock balances and audit logs always commit or roll back atomically."

Scene 4 (1:50-2:30) — Security, Swagger & React Frontend Integration
- Visual: Show JWT flow with token_version claim, Swagger UI (/swagger-ui.html) with BearerAuth modal, Postman collection, and React AuthContext + ProtectedRoute dynamically rendering navigation per role.
- Voiceover Explanation: "Security combines Spring Security 6, stateless JWT tokens with token-versioning revocation, and method-level @PreAuthorize rules. OpenAPI Swagger documentation and a complete Postman collection make API testing effortless, while the React frontend consumes every module through centralized Axios interceptors and role-aware routing."
```
