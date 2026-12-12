# ForgeERP End-to-End QA Test Plan

- **Audit Execution ID:** `FORGE-QA-20261126-001`
- **Target System:** ForgeERP / VoltCraft Manufacturing ERP (`ERP_Project` Spring Boot 3.4.5 + `ERP_Frontend` React 19 + MySQL 8.0.46 `manufacturing_erp`)
- **Audit Date:** 2026-11-26
- **QA Role:** Senior QA Engineer / ERP Test Architect
- **Test Strategy:** Live black-box & gray-box multi-role E2E testing against actual Spring Boot REST APIs (`http://localhost:8080`), live React web UI (`http://localhost:5173`), and live MySQL 8 database (`manufacturing_erp`).

## 1. Objectives & Non-Negotiable QA Rules
1. Validate full enterprise ERP workflows across all implemented roles (`ADMIN`, `MANAGER`, `SALES`, `PRODUCTION`, `WAREHOUSE`) and report missing roles (`INVENTORY / STORE KEEPER`).
2. Never modify business logic to pass tests, never disable security/JWT/RBAC, never mock database persistence, and never delete or truncate test records after execution.
3. Isolate all QA test records using unique execution identifier `FORGE-QA-20261126-001` across dedicated QA users, warehouses, customers, products, raw materials, and BOMs without overwriting existing seed/business records.
4. Verify every business transition directly against MySQL tables, foreign keys, inventory formulas, stock transaction ledgers, and audit actors.
5. Maintain strict security hygiene: zero raw passwords, JWT tokens, or secret keys exposed in any QA artifact.

## 2. System Architecture Discovered (Phase 1)
- **Backend Modules (22 packages, 17 REST Controllers, 76 OpenAPI paths):** Auth, Role, User, Employee, Category, Unit, Warehouse, Supplier, Customer, Product, BOM, Purchase & GRN, Sales & Delivery, Production, Inventory & Stock Transactions, Notifications, Dashboard, Reports.
- **Database Schema:** MySQL 8.0.46 InnoDB, Flyway migrations `V1`–`V4` applied, 28 tables (27 domain/security tables + `flyway_schema_history`), 44 foreign keys, non-negative stock `CHECK` constraint `chk_inventory_non_negative`, optimistic `@Version` columns, and pessimistic `SELECT ... FOR UPDATE` row locks on stock and order transitions.
- **Authentication & Security:** Stateless HMAC-SHA JWT (`JwtService`) with server-side revocation via `users.token_version`, BCrypt(12) password hashing, Spring Security `@EnableMethodSecurity` (`@PreAuthorize`), and service-level owner/sales-only scoping (`SecurityUtils.isSalesOnly()`).
- **Frontend Application:** React 19 + Vite 6 + Tailwind CSS v4 (`http://localhost:5173`), Axios JWT client, role-filtered sidebar, Notification Bell with inline Manager/Admin Sales Delete approval, Dark/Light theme settings.

## 3. Test Scope by Phase (15-Phase Audit)
| Phase | Scope | Verification Method |
|---|---|---|
| Phase 1 | Project, Controller, Security, Frontend & MySQL Discovery | Static code audit + OpenAPI + MySQL `information_schema` |
| Phase 2 | Unique QA Master Data & Opening Stock Setup | Live REST API calls (7 users, 5 warehouses, 3 customers, 5 FGs, 5 RMs, 5 active BOMs, 3 PO+GRNs) |
| Phase 3 | Authentication, JWT Claims & RBAC Negative/IDOR Matrix | All 5 roles + unauthenticated + cross-user IDOR + Sales scoping |
| Phase 4 | Sales Order & Inventory Workflows (Scenarios 1, 2, 3) | Exact stock setups: `100/100/100`, `100/20/10`, `0/0/0` in isolated QA warehouses |
| Phase 5 | Manager Approvals, Rejections, Concurrency & Sales Delete Notifications | Production approve/reject/modify, dual-manager race, PO approval race, Sales delete approval lifecycle |
| Phase 6 | Production Independent Lifecycle & 8 Negative Tests | Happy path + extra consumption variance + unapproved start, over-qty, negative qty, duplicate issue/complete, self-approval |
| Phase 7 | Production Completion Approval (Cases 1–4) | Completion approval/rejection gap audit, partial accepted (`90/100`, `10` rejected), overproduction block |
| Phase 8 | Warehouse & Dispatch Strict Rule Testing (Cases 1–7) | Full dispatch, 1-unit short atomic rollback, partial dispatch attempt, unauthorized dispatch, duplicate idempotency, cancel check |
| Phase 9 | Inventory Consistency & Concurrency Race | Receipt, reservation, release, production consumption, FG receipt, dispatch, +/- adjustments, transfers, 2-SO concurrent reservation race |
| Phase 10 | Direct MySQL Persistence & Audit Verification | Direct SQL invariant queries across all 28 tables |
| Phase 11 | Live Frontend E2E Testing (All 5 Roles) | Real browser automation on `http://localhost:5173` covering UI flows, reload persistence, notifications, theme, console/network errors |
| Phase 12 | 24 Edge Cases, Failure & Hard JVM Restart Persistence | Malformed inputs, duplicate SO, concurrent dispatch, immutability, unmapped route error handling, isolated port 8081 JVM kill/restart |
| Phase 13 | Performance & Security Audit | 50-request latency benchmark across 10 endpoints, pagination cap, N+1 inspection, JWT tamper/`alg:none`/expired/logout revocation, SQLi, IDOR |
| Phase 14–15 | Defect Registration, Metrics & Release Readiness Verdict | Persistent Markdown, JSON, and CSV artifacts in `docs/QA/` |

## 4. Entry & Exit Criteria
- **Entry:** MySQL 8 running with Flyway `V4`; Spring Boot backend live on port `8080`; React frontend live on port `5173`.
- **Exit:** All 15 phases executed; 100% of test data permanently preserved in MySQL; every failure logged honestly with root cause and severity; zero secrets leaked in reports.
