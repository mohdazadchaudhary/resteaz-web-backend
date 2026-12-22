# RestEaz Test Report

Date: 2026-12-07
Environment: Windows, Java 25.0.5.1, Spring Boot 4.0.8, PostgreSQL 18.6,
Node 24.15.0, Next.js 16.3.5, MapLibre GL JS 6.21.0.

## 1. Automated suites

| Suite | Command | Result |
|---|---|---|
| Backend | `cd restaurant-backend; .\mvnw.cmd test` | **128 tests, 0 failures, 0 errors** |
| Frontend unit | `cd resteaz-web; npm test` | **14 tests passed** (3 files) |
| Frontend typecheck | `npx tsc --noEmit` | **Pass** |
| Frontend production build | `npm run build` | **Pass**, 25 routes |
| Frontend lint | `npm run lint` | **0 errors**, 28 advisory warnings (`react-hooks/set-state-in-effect` kept as a documented warning) |

Backend test groups include: menu/order/payment services, routing engine
(Dijkstra, one-way, snapping), OSM importer, delivery pricing, delivery service,
road-network bounding box, inventory, purchasing, attendance, payroll,
analytics and CSV reports, staff authentication/tokens, plus PostgreSQL-backed
Spring context and repository flows.

Frontend Vitest tests cover coordinate validation, distance/duration/currency
formatting and map bounds.

## 2. Browser end-to-end verification

Performed against the running frontend (Next dev) and backend (Spring Boot jar)
with a real browser and the real PostgreSQL database.

| Workflow | Steps exercised | Result |
|---|---|---|
| Admin overview | `/admin` loaded KPIs from the DB (7 orders, AOV ₹280.67, tables, deliveries) | Pass |
| Admin auth | Unauthenticated `/admin` redirected to `/admin/login`; `admin` / `admin123` signed in; header showed the user and role; sign-out cleared the session | Pass |
| RBAC | Created `kitchen.demo` (KITCHEN); its sidebar showed only Kitchen Display and it was redirected to `/admin/kitchen`; direct `/admin/payroll` returned 403 | Pass |
| Sales analytics | `/admin/sales` range filters, series, breakdowns | Pass |
| Inventory | Created "Basmati Rice" (5 kg minimum), recorded a PURCHASE movement of 10 kg | Pass - stock 10 kg, value ₹600, ledger entry `+10`, low-stock alert cleared |
| Employees | Created `EMP-001` Asha Sharma, Head Chef, ₹30,000 | Pass |
| Attendance | Recorded 09:00-19:00 shift | Pass - 10 h worked, 2 h overtime computed |
| Payroll | Generated December payroll, marked it paid | Pass - ₹30,000 net; row `PAID` |
| Delivery board | `/admin/delivery` map, delivery #6 selected, courier Ravi shown, bbox road-network requests observed | Pass |
| Delivery order | Selected destination on map → backend route 498 m / 1 min → tray showed ₹20 fee → placed order | Pass - order #41 `DELIVERY`, fee ₹20, total ₹169; delivery #10 `LOCAL_GRAPH`, 498.4 m, 2 geometry points |
| Pickup order | Placed from the pickup tab | Pass - order #42 `PICKUP`, no table, no fee, delivery lookup `404` |
| Dine-in regression | QR table T1, placed order | Pass - order #43 `DINE_IN`, table 1 |
| Table billing | Dine-in order #62 opened session #1 (₹500); customer requested the bill; admin settled with COUNTER `E2E-RECEIPT-001` | Pass - session `SETTLED`, order paid via `TABLE_SETTLEMENT`, table freed |
| Realtime KDS | Kitchen board open, new order created through the API | Pass - order #65 appeared in 269 ms; the polling fallback interval is 20 s |
| Per-item KDS | Order #65 item advanced PENDING → PREPARING → READY; priority cycled NORMAL → HIGH | Pass - the order auto-moved to READY and the priority persisted in the board and API |
| PDF/Excel exports | Authenticated `GET /api/admin/reports/sales.pdf` and `inventory.xlsx` | Pass - HTTP 200, `application/pdf` with `%PDF`, XLSX content type with `PK` magic |
| Delivery tracking push | Order #41 tracking page open; delivery #10 changed to EN_ROUTE through the API | Pass - the page showed EN ROUTE after 248 ms (REST poll is 5 s) |
| Customer delivery map | MapLibre OSM tiles, pickup/destination markers, route geometry, fee breakdown | Pass |
| Customer pickup tab | Restaurant selector renders | Pass |
| Console errors | Checked during the flows above | None in the delivery/admin flows (the MapLibre worker was fixed by serving it from `public/maplibre`) |

Demo data created during verification (dev database): orders #41-43,
deliveries #6/#10, grocery item "Basmati Rice", employee `EMP-001`, one
attendance record and one payroll record. They are clearly test/demo records.

## 3. Known coverage gaps

- No committed automated browser E2E suite (the flows above were driven with
  browser automation but are not yet a CI test).
- No component-level React tests (Vitest covers pure helpers).
- No authentication tests because authentication is not implemented.
- No load/performance test for very large OSM imports.
- The offers UI (admin Offers page and checkout code field) was not exercised in
  a browser E2E run; the offer rules are covered by backend unit and context
  tests.
- PBF entity mapping is unit tested, but no real `.osm.pbf` fixture is committed,
  so the Osmosis reader loop itself is not covered by an automated test.
- Bill splitting and transfer are covered by service tests; the billing dialogs
  were verified by typecheck/build, not a browser E2E run.

## 4. Demo recordings

- `demo-videos/resteaz-admin-demo.mkv` (~94 s)
- `demo-videos/resteaz-customer-demo.mkv` (~139 s)

Recorded from the running app. MP4 conversion is documented but could not be
performed because ffmpeg is not installed; see `demo-videos/README.md`.
