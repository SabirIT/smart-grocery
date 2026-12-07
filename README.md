# Smart Grocery — Inventory, Billing & Business Management System

A full-stack single-store packaged grocery retail management platform built with **Java 21 / Spring Boot 3.4.2**, **MySQL 8.0**, **React 19 / TypeScript / Tailwind CSS v4**, **Tess4J OCR**, **ZXing QR**, and **OpenPDF**.

---

## Core Capabilities

- **First-Run Setup & Role-Based Security**:
  - Automatic first-run Store Owner (`ROLE_ADMIN`) setup wizard when zero users exist (`/api/auth/setup-status`, `/api/auth/setup-admin`).
  - JWT stored in `HttpOnly` cookie (`smart_grocery_token`) with `Bearer` fallback, CSRF header (`X-Requested-With`) + `Origin` checks, BCrypt password hashing, and audit logging.
  - Strict separation between **Owner / Admin (`ROLE_ADMIN`)** and **Store Staff (`ROLE_STAFF`)**.
- **OCR Packaging Registration (`Tess4J 5.13.0`)**:
  - Mobile/desktop camera capture or image upload extracts product name, brand, MRP, lot number, manufacturing date, expiry date, and barcode, followed by manual staff verification before inventory intake.
- **Batch-Level FEFO Inventory & QR Labels (`ZXing 3.5.3`)**:
  - Tracks multiple lots per SKU with MRP, selling price (`<= mrp`), purchase cost, manufacturing/expiry dates, and unique UUID QR tokens.
  - Serves downloadable PNG QR codes and printable OpenPDF shelf labels.
  - Enforces **First-Expired, First-Out (FEFO)** allocation with database `PESSIMISTIC_WRITE` row locks during checkout and blocks expired stock sales.
- **MRP-Inclusive GST POS Billing & Idempotency**:
  - Supports barcode scanning, QR batch scanning, quick catalog lookup, item/bill discounts, embedded GST calculation (`lineTotal * taxRate / (100 + taxRate)`), walk-in or registered customer billing, split/credit dues, UUID idempotency keys, and OpenPDF thermal/A4 receipts.
- **Purchases, Returns & Party Credit Settlement**:
  - Draft/Confirmed supplier purchase invoices creating or replenishing batches.
  - Invoice-linked returns classified as `RESELLABLE` (restocked), `DAMAGED`, or `EXPIRED`, with automatic customer balance and optional cash/UPI refund adjustment.
  - Customer receivable collections and supplier invoice payouts supporting automatic FIFO or manual document allocation.
- **Analytics & 9 Printable OpenPDF Reports**:
  - Operational dashboard (Admin financial metrics masked for Staff) and 9 downloadable PDF reports: Sales Summary, Purchase Summary, Inventory Valuation, Low-Stock Alerts, Near-Expiry Alerts, Expired Stock, Profit & Loss, Customer Receivables, and Supplier Payables.

---

## Architecture & Directory Layout

```
├── backend/                     # Spring Boot 3.4.2 (Java 21 + Maven)
│   ├── src/main/java/com/smartgrocery/
│   │   ├── controller/          # 17 REST controllers (/api/**)
│   │   ├── service/             # Business services & OpenPDF/ZXing/Tess4J impls
│   │   ├── repository/          # Spring Data JPA repositories
│   │   ├── entity/              # JPA entities validated against schema.sql
│   │   ├── dto/                 # Request & response Java records
│   │   ├── mapper/              # Explicit entity-to-DTO mappers
│   │   ├── security/            # JWT cookie filter, RBAC handlers, CORS/Origin checks
│   │   └── exception/           # Centralized ApiErrorResponse handler
│   ├── src/main/resources/db/   # schema.sql (20 tables) & seed.sql
│   ├── src/test/java/           # Unit & @WebMvcTest MockMvc security test suites
│   ├── Dockerfile               # Multi-stage Java 21 + Tesseract OCR runtime image
│   └── .env.example
├── src/                         # React 19 + TypeScript + Vite + Tailwind CSS v4
│   ├── api/                     # Axios client & modular typed endpoint wrappers
│   ├── components/              # Reusable UI primitives (modals, tables, pagination)
│   ├── pages/                   # AuthGate + 14 operational views
│   ├── types/                   # TypeScript interfaces matching backend DTOs
│   └── utils/                   # INR currency, date, and UUID helpers
├── nginx/default.conf           # Nginx reverse proxy (/api -> backend:8080) & SPA routing
├── Dockerfile.frontend          # Multi-stage Node 22 + Nginx image
├── docker-compose.yml           # MySQL 8.0 + Spring Boot + React/Nginx stack
└── .env.docker.example
```

---

## Database Schema Overview

`backend/src/main/resources/db/schema.sql` provisions **20 normalized InnoDB tables** (with Hibernate configured in strict `ddl-auto: validate` mode):

- **Identity & Store Config**: `roles`, `users`, `user_roles`, `store_settings`, `audit_logs`
- **Catalog & Intake**: `categories`, `products`, `product_batches`, `ocr_records`
- **Procurement & Stock Ledger**: `suppliers`, `purchases`, `purchase_items`, `stock_movements`
- **Sales & Returns**: `customers`, `sales`, `sale_items`, `product_returns`, `return_items`
- **Payments & Allocations**: `payments`, `payment_allocations`

---

## Running Locally on Windows 11

### Prerequisites
- **Java 21 (JDK)** & **Maven 3.9+**
- **MySQL 8.0+** running locally on port `3306`
- **Node.js 20+ / npm**
- **Tesseract OCR for Windows** (e.g., `C:\Program Files\Tesseract-OCR\tessdata` containing `eng.traineddata`)

### 1. Configure & Start Backend
```powershell
cd backend
copy .env.example .env
# Edit .env with your MySQL credentials, JWT_SECRET (>=32 chars), and TESSDATA_PREFIX
mvn spring-boot:run
```
- API listens on `http://localhost:8080/api`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- On first startup, Spring automatically executes `schema.sql` and `seed.sql` (creating `ROLE_ADMIN`, `ROLE_STAFF`, default store settings, and initial categories).

### 2. Configure & Start Frontend
From the repository root:
```powershell
copy .env.example .env
npm install
npm run dev
```
- Frontend opens at `http://localhost:3000`.
- Visit `http://localhost:3000` to complete the one-time **Store Owner Setup** wizard.

---

## Running with Docker Compose

1. Create `.env` at the project root from `.env.docker.example`:
   ```bash
   cp .env.docker.example .env
   ```
   Set strong passwords for `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`, and `JWT_SECRET` (at least 32 characters).
2. Build and launch all containers (`mysql`, `backend`, `frontend`):
   ```bash
   docker compose up --build
   ```
3. Open `http://localhost:3000` (Nginx serves the React SPA and proxies `/api/*` requests to the Spring Boot container).

---

## Running Tests & Builds

### Backend Unit & Security Tests (Maven)
```powershell
cd backend
mvn test
```

### Frontend Type-Check & Production Build
```powershell
npm run lint
npm run build
```

---

## REST API Module Summary

| Module | Base Path | Access |
| --- | --- | --- |
| Auth & Setup | `/api/auth/**` | Public (`setup-status`, `setup-admin`, `login`), Authenticated (`me`, `logout`) |
| Users | `/api/users/**` | `ROLE_ADMIN` |
| Categories & Products | `/api/categories/**`, `/api/products/**` | Read + Product create (`ADMIN`, `STAFF`); Catalog updates/status (`ADMIN`) |
| Batches & QR Labels | `/api/batches/**` | Read/Create + QR PNG/PDF (`ADMIN`, `STAFF`); Status & QR regenerate (`ADMIN`) |
| OCR Registration | `/api/ocr/**` | `ROLE_ADMIN`, `ROLE_STAFF` |
| Suppliers & Purchases | `/api/suppliers/**`, `/api/purchases/**` | `ROLE_ADMIN` |
| Inventory & Alerts | `/api/inventory/**` | Read/Alerts/Movements (`ADMIN`, `STAFF`); Adjustments (`ADMIN`) |
| Customers & POS Sales | `/api/customers/**`, `/api/sales/**` | `ROLE_ADMIN`, `ROLE_STAFF` (Customer deactivation `ADMIN` only) |
| Product Returns | `/api/returns/**` | `ROLE_ADMIN` |
| Payments & Dues | `/api/payments/**` | Customer dues/collections (`ADMIN`, `STAFF`); Supplier payouts & full ledger (`ADMIN`) |
| Dashboard & PDF Reports | `/api/dashboard/**`, `/api/reports/**` | Dashboard summary (`ADMIN`, `STAFF` with financials masked); Profit & Reports (`ADMIN`) |
| Store Settings & Health | `/api/settings`, `/api/system/health` | Settings read (`ADMIN`, `STAFF`), Settings write (`ADMIN`), Health (`Public`) |
