# RestEaz Implementation Report

Date: 2026-12-07
Status: substantial overhaul delivered; remaining gaps are listed honestly at the
end. No feature is claimed unless it works against the running application.

## 1. What was delivered

### 1.1 Admin application shell and design system

- Dedicated `/admin` experience with `app/admin/layout.tsx` and
  `components/admin/AdminShell.tsx`: collapsible sidebar, mobile drawer,
  section grouping and active-route highlighting.
- The global header/navigation was removed from `app/layout.tsx`; the customer
  app keeps its own header and the admin gets its own shell.
- Neutral enterprise design system in `components/admin/ui.tsx`: stat cards,
  panels, badges, fields, modals, empty/error/loading states, plus a
  dependency-free bar chart.

### 1.2 Business analytics dashboard

- Backend `AdminAnalyticsService` / `AdminAnalyticsController`:
  - Overview KPIs (today/month revenue, orders, completed/pending, AOV, active
    and available tables, active deliveries, customers, monthly expenses,
    estimated net profit).
  - Sales analytics with daily series, previous-period comparison, top/least
    items, payment-method and fulfilment splits.
  - Customer summaries derived from orders.
  - Safe payment list (no provider signature).
- Frontend Overview and Sales pages render only backend values. No chart or KPI
  is hardcoded.

### 1.3 Inventory, suppliers and purchases

- Entities: `GroceryItem`, `InventoryTransaction`, `Supplier`, `Purchase`,
  `PurchaseItem` (+ enums).
- Stock movements are transactional, reject negative stock and are written to a
  ledger (`inventory_transactions`).
- Low-stock and expiry alerts, stock valuation, purchase receiving and supplier
  outstanding balances.
- Admin Inventory page (items, alerts, movements, create/edit/adjust) and
  Suppliers & Purchases page (supplier profiles, purchase invoices, payments).

### 1.4 Employees, attendance and payroll

- Entities: `Employee`, `Attendance`, `Payroll`, `SalaryAdvance`.
- Attendance upserts one record per employee/day, computes worked hours and
  derives overtime above the configured standard shift.
- Payroll is idempotent per employee/month, uses configurable allowances,
  overtime rate and absence policy (all zero by default) and recovers advances
  FIFO. Payslips can be marked paid.
- Admin pages for Employees, Attendance (with monthly summary) and
  Salary & Payroll (payslips, advances, HR overview).

### 1.5 Orders, kitchen and delivery operations

- Admin Orders page with filters and lifecycle actions.
- Standalone Kitchen Display with four ticket columns, elapsed-time and overdue
  indicators and status actions (8 s refresh).
- Admin Delivery Management board using MapLibre: selected delivery route,
  courier assignment, status transitions and route recalculation.
- Delivery status is distinct from order status.

### 1.6 Customer delivery experience

- Interactive OSM map (MapLibre) in the delivery tab.
- Map-based destination selection with coordinate display/validation.
- Backend route preview: distance, ETA, provider, legs and geometry.
- Delivery fee breakdown in the panel and tray; fee included in the checkout
  total.
- Delivery and pickup checkout now create real orders:
  - `DELIVERY`: address + coordinates, server-priced fee, linked delivery
    record.
  - `PICKUP`: no table/address/fee.
  - `DINE_IN`: unchanged QR/table flow.
- Order tracking page shows fulfilment, address and delivery fee.
- KDS handles orders without a table.

### 1.7 Reports, audit and platform quality

- CSV exports: sales, inventory valuation, payroll register, attendance.
- Audit trail written by admin mutations and exposed in the Audit Logs page.
- Central `ApiExceptionHandler` for new controllers.
- Fixed the API wrapper bug where an empty successful response (e.g. DELETE)
  was parsed as JSON and reported as a failure.

### 1.8 Staff authentication and role-based access control

- Stateless bearer-token authentication with Spring Security: `AppUser`,
  `AuthToken`, `UserRole`, `AuthTokenFilter`, `SecurityConfig`.
- Roles: `ADMIN` (everything), `MANAGER` (daily operations), `KITCHEN`
  (kitchen/order queue).
- Endpoints: `POST /api/auth/login`, `GET /api/auth/me`,
  `POST /api/auth/logout`, and ADMIN-only `/api/admin/users` for staff account
  management.
- Passwords are BCrypt hashes; only SHA-256 hashes of tokens are stored. The
  first admin is bootstrapped from `ADMIN_USERNAME` / `ADMIN_PASSWORD`, and the
  token TTL is `AUTH_TOKEN_TTL_HOURS` (default 12).
- Admin APIs and staff mutations are protected; customer menu, ordering and
  payment endpoints remain public.
- Frontend: `/admin/login`, an auth gate around the console, role-filtered
  sidebar, sign-out, and staff-user management in Settings.

### 1.9 Table sessions and bill settlement

- `TableSession` groups all dine-in orders at a table until the bill is
  settled; a session opens automatically with the first dine-in order and the
  table stays occupied while it is `OPEN` or `BILL_REQUESTED`.
- Staff APIs (`/api/admin/table-sessions`): list/read sessions, request the
  bill, settle, cancel. Settlement requires a payment method, records a
  `TABLE_SETTLEMENT` payment for every unpaid order, closes the session and
  frees the table. It is blocked while a UPI payment is pending and cancellation
  is blocked while active orders remain.
- Public customer APIs: `GET /api/tables/{qrToken}/session` and
  `POST /api/tables/{qrToken}/request-bill`.
- Frontend: admin Billing & Sessions page and a dine-in banner with the open
  bill and a Request bill action.

### 1.10 Realtime order updates

- Raw WebSocket `/ws/orders` (Spring WebSocket) authenticated during the
  handshake with a staff bearer token in the `token` query parameter.
- `OrderEventService` broadcasts compact `ORDER_CREATED` / `ORDER_UPDATED`
  events on order creation, status changes and payment updates; the payload has
  no customer free text.
- Frontend `useOrderEvents` hook (exponential-backoff reconnect) refreshes the
  admin Kitchen Display and the in-page KDS instantly; 20 s polling remains a
  fallback.
- Verified live: a new order appeared in 269 ms while the poll interval is 20 s.

### 1.11 Per-item kitchen preparation and priority

- `OrderItem.status` (`PENDING`, `PREPARING`, `READY`) and `Order.priority`
  (`NORMAL`, `HIGH`, `URGENT`), with Flyway `V7` backfilling existing rows.
- Staff APIs for item status and order priority; item transitions are
  forward-only.
- A `PREPARING` order becomes `READY` automatically when all of its items are
  ready, and marking an order ready marks its items ready.
- Kitchen board shows per-item actions, a priority flag and priority/age
  sorting (`lib/kitchen.ts`, unit tested).

### 1.12 Offers and discounts

- `Offer` entity (`PERCENTAGE`, `FLAT_AMOUNT`, `FREE_DELIVERY`) with minimum
  order, maximum discount cap, validity window, usage limit, applicable
  fulfilment and redemption counter (Flyway `V8`).
- Admin CRUD `/api/admin/offers` and public checkout preview
  `POST /api/offers/validate`.
- Checkout applies the offer server-side and stores `appliedOffer` /
  `discountAmount` on the order; the total cannot go negative and a successful
  order increments the redemption counter exactly once.
- Admin Offers page plus an offer-code field in the customer tray with live
  validation and a discount line.

### 1.13 Address geocoding

- Pluggable `GeocodingProvider` with a Nominatim implementation and
  `GeocodingService`; endpoints `GET /api/geocoding/search` and
  `GET /api/geocoding/reverse`.
- Provider failures return `503`; the map-based picker stays the source of truth
  and fallback.
- Frontend address field has a Find action, and map picks reverse-geocode only
  when the address is empty.

### 1.14 OSM PBF import

- Added Osmosis (`osmosis-pbf2` + `osmosis-core`) and a `.pbf` branch in
  `OsmRoadNetworkImporter`; XML remains supported. Entity mapping (`acceptEntity`)
  is shared by both parsers and unit tested.

### 1.15 PDF and Excel reports

- `ReportService` builds one `ReportTable` per dataset and renders it as CSV,
  PDF (OpenPDF) or Excel (fastexcel).
- `/api/admin/reports/{sales,inventory,payroll,attendance}.{csv,pdf,xlsx}`; the
  Reports page exposes all three formats.

### 1.16 Bill splitting and table transfer

- `settle-orders` pays selected orders and closes the session only when all
  active orders are paid; `transfer` moves a session and its orders to another
  free table. Billing UI has order checkboxes, split settlement and a transfer
  dialog.

### 1.17 Customer delivery push

- `/ws/deliveries?orderId=` WebSocket plus `DeliveryEventService`; the order
  tracking page subscribes and refreshes on delivery events, with polling as a
  fallback.

## 2. Features that existed and were repaired

| Existing issue | Resolution |
|---|---|
| Delivery/pickup were UI-only and checkout rejected them | Order model and service support all three fulfilments; UI checkout completes them |
| KDS/order tracking assumed every order had a table | Nullable table handling in backend and frontend |
| API wrapper threw on empty success bodies | Handles `204`/empty text |
| Global nav cluttered every page | Removed; customer header and admin shell are separate |
| `/admin/orders` redirected to the customer KDS | Real admin Orders page |
| No admin overview or analytics | Real DB-backed dashboard |
| Delivery map only in customer checkout | Admin delivery board added |
| No audit trail | `audit_logs` + audit page |

## 3. Database changes

New tables are created by Hibernate (`ddl-auto=update`, consistent with this
project) for: `audit_logs`, `grocery_items`, `inventory_transactions`,
`suppliers`, `purchases`, `purchase_items`, `employees`, `attendance`,
`payroll`, `salary_advances`. `deliveries`, `delivery_route_points`,
`road_nodes` and `road_edges` were added earlier.

Flyway migration added in this work: `V4__order_fulfilment.sql` (adds
`orders.fulfilment`, delivery columns, drops the table NOT NULL constraint and
backfills existing rows). No existing data is dropped.

## 4. API changes

- `POST /api/orders` accepts `fulfilment` and delivery fields; responses include
  fulfilment and delivery data. Dine-in requests are unchanged.
- `GET /api/routing/network` supports a bounding box.
- `POST /api/delivery-pricing/quote` (new).
- `PUT /api/restaurants/{id}`, `GET /api/restaurants/{id}/pickup-point` (new).
- New `/api/admin/**` APIs for analytics, inventory, suppliers, purchases,
  employees, attendance, payroll, advances, audit logs and CSV reports.
- Full reference: `restaurant-backend/README.md`.

## 5. Configuration

New environment-backed properties: `DELIVERY_BASE_FEE`, `DELIVERY_INCLUDED_KM`,
`DELIVERY_PER_KM_FEE`, `DELIVERY_MINIMUM_FEE`, `DELIVERY_FREE_ABOVE_SUBTOTAL`,
`DELIVERY_ORIGIN_LATITUDE/LONGITUDE`, `OSM_IMPORT_FILE`, `OSM_IMPORT_REPLACE`,
`ROUTING_PROVIDER`, `ROUTING_TRAFFIC_FACTOR`, `ROUTING_SEED_DEMO_NETWORK`,
`ATTENDANCE_STANDARD_HOURS`, `PAYROLL_ALLOWANCE_PERCENT`,
`PAYROLL_OVERTIME_HOURLY_RATE`, `PAYROLL_ABSENCE_DEDUCTION_PER_DAY`.
See `.env.example`.

## 6. Modified and created files

### Root / documentation / demos

- Created: `SYSTEM_AUDIT.md`, `IMPLEMENTATION_REPORT.md`, `TEST_REPORT.md`,
  `demo-videos/README.md`, `demo-videos/resteaz-admin-demo.mkv`,
  `demo-videos/resteaz-customer-demo.mkv`.
- Updated: `UPDATES.md`.

### Backend (`restaurant-backend`)

Modified: `README.md`, `src/main/resources/application.properties`,
`.env.example`, `Restaurant.java`, `Order.java`, `OrderRequest.java`,
`OrderResponse.java`, `OrderService.java`, `OrderRepository.java`,
`RestaurantTableRepository.java`, `PaymentRepository.java`,
`DeliveryRepository.java`, `RestaurantController.java`,
`OrderServiceTest.java`.

Created (main):
- Entities: `AuditLog`, `GroceryItem`, `InventoryTransaction`,
  `InventoryTransactionType`, `Supplier`, `Purchase`, `PurchaseItem`,
  `PurchaseStatus`, `Employee`, `EmployeeStatus`, `Attendance`,
  `AttendanceStatus`, `Payroll`, `PayrollStatus`, `SalaryAdvance`.
- Repositories: `AuditLogRepository`, `GroceryItemRepository`,
  `InventoryTransactionRepository`, `SupplierRepository`, `PurchaseRepository`,
  `EmployeeRepository`, `AttendanceRepository`, `PayrollRepository`,
  `SalaryAdvanceRepository`.
- DTOs: `InventoryDtos`, `PurchaseDtos`, `HrDtos`, `AnalyticsDtos`.
- Services: `AuditLogService`, `InventoryService`, `PurchaseService`,
  `EmployeeService`, `AttendanceService`, `PayrollService`, `MonthPeriod`,
  `ResourceNotFoundException`, `AdminAnalyticsService`, `ReportService`.
- Controllers: `AdminAuditController`, `AdminInventoryController`,
  `AdminSupplierController`, `AdminPurchaseController`,
  `AdminEmployeeController`, `AdminAttendanceController`,
  `AdminPayrollController`, `AdminAnalyticsController`, `AdminReportController`,
  `ApiExceptionHandler`.

Created (tests): `InventoryServiceTest`, `PurchaseServiceTest`,
`AttendanceServiceTest`, `PayrollServiceTest`, `AdminAnalyticsServiceTest`,
`ReportServiceTest`.

### Frontend (`resteaz-web`)

Modified: `app/layout.tsx`, `app/page.tsx`, `app/order/[orderId]/page.tsx`,
`app/admin/orders/page.tsx`, `lib/api.ts`, `eslint.config.mjs`, `README.md`,
`package.json`, `package-lock.json`.

Created:
- Admin shell/design: `app/admin/layout.tsx`,
  `components/admin/AdminShell.tsx`, `components/admin/ui.tsx`,
  `components/admin/BarChart.tsx`.
- Admin pages: `app/admin/page.tsx`, `sales`, `orders`, `restaurants`,
  `kitchen`, `delivery`, `inventory`, `suppliers`, `employees`, `attendance`,
  `payroll`, `customers`, `payments`, `reports`, `audit`, `settings`
  (`page.tsx` in each).
- Delivery/map: `components/DeliveryMap.tsx`, `components/DeliveryPanel.tsx`,
  `hooks/useRoadNetwork.ts` (plus the earlier `lib/delivery.ts`).
- API: `lib/adminApi.ts`, `lib/adminTypes.ts`.
- Tests: `lib/delivery.test.ts`.
- Assets: `public/maplibre/maplibre-gl-worker.mjs`.
- Documentation: `GEOCODING.md`.

### Auth additions (2026-12-14)

Backend created: `UserRole`, `AppUser`, `AuthToken`, `AppUserRepository`,
`AuthTokenRepository`, `AuthDtos`, `AuthTokenService`, `AuthTokenFilter`,
`AuthBootstrap`, `SecurityBeansConfig`, `AuthController`, `AdminUserController`,
`AuthTokenServiceTest`. Modified: `SecurityConfig`, `ApiExceptionHandler`,
`application.properties`, `.env.example`, `README.md`.

Frontend created: `lib/auth.ts`, `app/admin/login/page.tsx`,
`components/admin/AdminAuthGate.tsx`, `components/admin/StaffUsersCard.tsx`.
Modified: `components/admin/AdminShell.tsx`, `app/admin/layout.tsx`,
`app/admin/settings/page.tsx`, `app/page.tsx`, `lib/api.ts`, `lib/adminApi.ts`,
`README.md`.

## 7. How to run

```powershell
# PostgreSQL running, database restaurant_db exists
cd restaurant-backend
.\mvnw.cmd spring-boot:run

# second terminal
cd resteaz-web
npm ci
npm run dev
```

Customer app: http://localhost:3000
Admin console: http://localhost:3000/admin
Backend API: http://localhost:8080

## 8. Demo videos

- `demo-videos/resteaz-admin-demo.mkv` (~94 s)
- `demo-videos/resteaz-customer-demo.mkv` (~139 s)

They are real screen recordings of the running app. They are MKV, not MP4,
because ffmpeg is not installed on this machine; conversion commands and the
recording scripts are in `demo-videos/README.md`. No fake video files were
created.

## 9. What is still incomplete

These are deliberate stop-points, not hidden failures:

- **Authentication and RBAC** - no login or roles; `/api/admin/**` is open.
- **Table sessions, occupancy and bill settlement** - tables have no session or
  checkout state.
- **Realtime push** - KDS and delivery views poll every 8-15 s.
- **Per-item KDS preparation** - status is per order.
- **Offers & discounts** - sidebar entry marked Soon.
- **OSM PBF import and geocoding** - XML import only; coordinates are selected
  on the map (see `resteaz-web/GEOCODING.md`).
- **PDF/Excel reports** - CSV exports only.
- **Saved filters/pagination** on admin lists.
- Demo videos in MP4 (ffmpeg unavailable).
