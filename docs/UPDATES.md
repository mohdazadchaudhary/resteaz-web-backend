# Project Updates

Chronological log of changes to RestEaz. Timestamps are local to the development
machine (Asia/Kolkata, UTC+05:30).

## 2026-12-22 21:32 (+05:30) - PBF import, PDF/Excel reports, bill splitting/transfer, delivery push

### OSM PBF import

- Added `osmosis-pbf2` / `osmosis-core` and a PBF branch to
  `OsmRoadNetworkImporter`: `.pbf` files stream through Osmosis into the same
  import model as XML (which remains supported).
- Entity mapping is unit tested (`OsmRoadNetworkImporterPbfTest`); the Osmosis
  reader loop has no committed PBF fixture.

### PDF/Excel reports

- `ReportService` now builds one report table per dataset; CSV, PDF (OpenPDF)
  and Excel (`.xlsx`, fastexcel) render the same rows.
- New endpoints under `/api/admin/reports`: `sales`, `inventory`, `payroll` and
  `attendance` in `.pdf` and `.xlsx` (CSV unchanged). The admin Reports page
  offers CSV/PDF/Excel for each report.

### Bill splitting and table transfer

- `POST /api/admin/table-sessions/{id}/settle-orders` settles selected orders;
  the session closes only when every active order is paid.
- `POST /api/admin/table-sessions/{id}/transfer` moves a session and all its
  orders to another free, active table.
- The Billing page has per-order checkboxes, "Settle selected" and a transfer
  dialog.

### Customer delivery push

- New order-filtered `/ws/deliveries?orderId=` WebSocket plus
  `DeliveryEventService`; delivery creation, status changes and route
  recalculation push to the customer tracking page.
- The tracking page refreshes immediately on events; REST polling stays as a
  fallback.

### Verification

- Backend **128 tests**, frontend **14 tests**; typecheck, production build and
  lint pass.
- Live checks: `sales.pdf` returns `%PDF` and `inventory.xlsx` returns `PK` with
  the correct HTTP content types; delivery #10 changed to `EN_ROUTE` and the
  open tracking page updated in **248 ms** (polling interval 5 s).

## 2026-12-22 20:45 (+05:30) - Table reactivation and delivery tracking

- Admin Tables can now reactivate an inactive table (previously deactivation was
  the only action).
- The customer order tracking page shows a delivery card for `DELIVERY` orders:
  status, destination address, courier name/phone, ETA, distance and
  dispatch/delivery timestamps. It refreshes with the existing 5 s polling.
- Frontend only: 13 tests, typecheck, production build and lint pass.
- OSM PBF import was attempted first but the Osmosis dependency/API did not fit
  the time box; it stays the next queued backend task.

## 2026-12-22 20:40 (+05:30) - Address geocoding for delivery

### Backend

- Added a pluggable `GeocodingProvider` with a Nominatim (OpenStreetMap)
  implementation and `GeocodingService`.
- Endpoints: `GET /api/geocoding/search?query=&limit=` and
  `GET /api/geocoding/reverse?latitude=&longitude=`.
- Provider failures return `503` so clients fall back to map selection;
  geocoding can be disabled with `GEOCODING_ENABLED=false`.
- Configuration: `GEOCODING_PROVIDER`, `GEOCODING_BASE_URL`,
  `GEOCODING_USER_AGENT`.

### Frontend

- The delivery address field has a **Find** button that places the first match on
  the map. Clicking the map reverse-geocodes and fills the address only when it
  is empty. The map picker remains the source of truth and the fallback.
- `GEOCODING.md` now documents the implemented integration, provider policy and
  production guidance; the Settings page shows the geocoding configuration.

### Verification

- Backend **121 tests** (6 new geocoding tests), frontend 13 tests; typecheck,
  build and lint pass.
- The Nominatim HTTP call is an external integration and is not unit tested; the
  service contract is covered with a mocked provider.

## 2026-12-22 20:28 (+05:30) - Offers and discounts

### Backend

- Added `Offer` (`PERCENTAGE`, `FLAT_AMOUNT`, `FREE_DELIVERY`) with minimum
  order, maximum discount cap, validity window, usage limit, applicable
  fulfilment and a redemption counter (Flyway `V8__offers.sql`).
- Admin CRUD at `/api/admin/offers`; public preview at
  `POST /api/offers/validate`.
- Checkout applies the offer server-side: the discount hits the food subtotal
  (or the delivery fee for free delivery) and is capped so the total never goes
  negative. Redemptions increment once per created order; idempotent retries do
  not double count.
- Order responses expose `offerCode`, `offerName` and `discountAmount`.

### Frontend

- Admin **Offers & Discounts** page (create/edit/activate/delete, limits and
  validity) - the last "Soon" module is now live.
- Checkout has an offer-code field with live validation, a discount row and the
  discounted total; the code is sent with the order.

### Verification

- Backend **115 tests**, frontend **13 tests**; typecheck, production build
  (25 routes) and lint pass.
- Offer rules are covered by unit and Spring-context tests; the offer UI was
  not exercised in a browser E2E run in this session.

## 2026-12-22 20:02 (+05:30) - Per-item kitchen preparation and order priority

### Backend

- Added `OrderItemStatus` (`PENDING`, `PREPARING`, `READY`) on every order line
  and `OrderPriority` (`NORMAL`, `HIGH`, `URGENT`) on orders. Flyway
  `V7__item_preparation_and_priority.sql` backfills existing rows from their
  order status.
- New staff APIs: `PATCH /api/orders/{orderId}/items/{itemId}/status` and
  `PATCH /api/orders/{id}/priority` (ADMIN/MANAGER/KITCHEN).
- Rules: item transitions are forward-only; when every item of a `PREPARING`
  order is `READY` the order becomes `READY`; marking the order `READY` marks
  all items ready.
- Order responses now include item IDs/statuses and the order priority.

### Frontend

- Kitchen board shows per-item status with **Start** / **Mark ready** actions,
  a priority flag cycling `NORMAL → HIGH → URGENT`, and sorts tickets by
  priority then age (`lib/kitchen.ts`, unit tested).

### Verification

- Backend **106 tests**, frontend **13 tests**; typecheck, build and lint pass.
- Browser end-to-end: order #65's item moved `PENDING → PREPARING → READY`, the
  order auto-moved to the Ready column, and priority changed `NORMAL → HIGH` in
  both the board and the API.

## 2026-12-21 10:41 (+05:30) - Realtime order events over WebSockets

### Backend

- Added a raw WebSocket endpoint `/ws/orders` (Spring WebSocket) with a
  handshake interceptor that requires a valid staff bearer token in the `token`
  query parameter.
- `OrderEventService` broadcasts compact JSON events (`ORDER_CREATED`,
  `ORDER_UPDATED`) on order creation, status changes and payment updates. The
  payload contains no customer free text.
- `OrderWebSocketHandler` tracks sessions, removes dead connections and
  serializes sends per session.

### Frontend

- `useOrderEvents` hook with exponential-backoff reconnection, enabled only for
  signed-in staff.
- The admin Kitchen Display and the in-page KDS refresh immediately on events;
  20 s polling remains as a fallback. `lib/realtime.ts` builds the socket URL
  (http→ws, https→wss, encoded token) and is unit tested.

### Verification

- Backend **103 tests**, frontend **10 tests**; typecheck, build and lint pass.
- Browser end-to-end: with the kitchen board open, a newly created order
  appeared in **269 ms** while the polling fallback interval is 20 s.

## 2026-12-21 09:51 (+05:30) - Table sessions and bill settlement

### Backend

- Added `TableSession` (statuses `OPEN`, `BILL_REQUESTED`, `SETTLED`,
  `CANCELLED`) and linked dine-in orders through `orders.table_session_id`
  (Flyway `V6__table_sessions.sql`). A session opens automatically with the
  first dine-in order.
- Staff APIs under `/api/admin/table-sessions`: list/read, request bill, settle,
  cancel. Settlement records `TABLE_SETTLEMENT` payments, marks unpaid orders
  paid, closes the session and frees the table. It is blocked while a UPI
  payment is pending and never closes a session with active orders.
- Public customer APIs: `GET /api/tables/{qrToken}/session` and
  `POST /api/tables/{qrToken}/request-bill`. The staff-mutation rule initially
  blocked the latter with 401; an explicit permit rule fixed it.
- `OrderResponse` now includes `tableSessionId`.

### Frontend

- New admin **Billing & Sessions** page: live sessions, bill/paid/due totals,
  order lines, bill request, settlement modal and session close.
- The dine-in banner shows the open bill and a customer **Request bill** action.

### Verification

- Backend **102 tests** (8 new session tests); frontend 7 tests; typecheck,
  production build (24 routes) and lint pass.
- Browser end-to-end: dine-in order #62 opened session #1 (₹500); the customer
  requested the bill; the admin settled it via COUNTER with reference
  `E2E-RECEIPT-001`; the session became `SETTLED`, the order was paid through
  `TABLE_SETTLEMENT`, and the table was freed.

## 2026-12-14 22:44 (+05:30) - Product requirements document

- Added `PRD.md`: product summary, personas, prioritized functional
  requirements (P0/P1/P2) with acceptance criteria and honest per-module status,
  non-functional requirements, UX principles, release phases, open questions,
  out-of-scope list and end-to-end acceptance scenarios.
- Mirrored into both repositories under `docs/`.

## 2026-12-14 22:39 (+05:30) - Staff account deletion, auth-table migration and database verification

- Added `DELETE /api/admin/users/{id}` (ADMIN only): revokes the user's tokens,
  deletes the account, refuses self-deletion and refuses to remove the last
  active admin. Every change is written to the audit trail.
- Staff Users & Roles UI now has a Delete action (disabled for your own
  account) next to Disable/Enable.
- Added Flyway `V5__staff_authentication.sql` so `app_users` and `auth_tokens`
  exist independently of Hibernate schema update.
- Verified PostgreSQL: 27 tables in `restaurant_db`, including `app_users` and
  `auth_tokens`; Flyway history shows V1-V5 all successful. The project is
  relational only - there are no MongoDB-style collections.
- Tests: backend **94 tests** (3 new deletion tests), frontend 7 tests,
  typecheck/build/lint pass.

## 2026-12-14 22:26 (+05:30) - Staff authentication and role-based access control

### Backend

- Added `AppUser` and `AuthToken` entities plus `UserRole`
  (`ADMIN`, `MANAGER`, `KITCHEN`). Passwords are BCrypt hashes; only SHA-256
  hashes of bearer tokens are stored.
- Added `/api/auth/login`, `/api/auth/me`, `/api/auth/logout` and
  `/api/admin/users` (list/create/update, ADMIN only).
- Replaced the permissive security configuration with stateless bearer-token
  security: admin APIs and staff mutations are protected while customer menu,
  ordering and payment endpoints remain public. ADMIN has full access, MANAGER
  runs operations, KITCHEN works the order queue.
- The first admin is bootstrapped from `ADMIN_USERNAME` / `ADMIN_PASSWORD`;
  token lifetime is `AUTH_TOKEN_TTL_HOURS` (default 12).
- `AuthTokenServiceTest` added (6 tests). Backend total: **91 tests**.

### Frontend

- Added tab-scoped session storage (`lib/auth.ts`), bearer headers in both API
  clients, a `/admin/login` page, an auth gate around the admin console,
  sign-out, role-filtered navigation and ADMIN-only staff user management in
  Settings.
- KITCHEN users are redirected to the Kitchen Display; the in-page KDS status
  actions are disabled when signed out.
- Spring error bodies are normalized into readable messages.
- Verified in the browser: unauthenticated `/admin` redirects to login; admin
  login works; KITCHEN navigation is restricted; a direct `/admin/payroll`
  request returns 403; sign-out clears the session.

### Notes

- Development bootstrap credentials are `admin` / `admin123`; set
  `ADMIN_PASSWORD` before deploying.
- Tokens live in `sessionStorage` (tab-scoped). Customer accounts, password
  reset and MFA are not implemented.

## 2026-12-07 19:04 (+05:30) - Context handoff and repository synchronization

- Saved `PROJECT_CONTEXT.md` with the current state, run instructions, test
  commands, known gaps, prioritized next tasks and tomorrow's test plan.
- Mirrored the shared reports into both repositories under `docs/` so each repo
  is self-contained on GitHub: `PROJECT_CONTEXT.md`, `SYSTEM_AUDIT.md`,
  `IMPLEMENTATION_REPORT.md`, `TEST_REPORT.md` and `UPDATES.md`.
- Both repositories are on `main` and in sync with `origin/main`; latest feature
  commits: `7aa1a56` (backend) and `5badef8` (frontend).
- Unstaged non-source leftovers (empty backend `mvn` file, FlutterFlow-generated
  `.vscode` metadata); `.vscode/` is now ignored by the frontend repository.
- Demo recordings stay in the workspace `demo-videos/` folder (binary MKV) and
  are documented rather than committed to git.
- Next task queued: authentication and role-based access control, followed by
  table sessions/bill settlement and realtime updates.

## 2026-12-07 18:03 (+05:30) - Platform overhaul: admin ERP, analytics, inventory, HR, reports and fulfilment

### Audit and planning

- Added `SYSTEM_AUDIT.md`: current module status, bugs/inconsistencies, security
  and performance findings and a phased roadmap.

### Backend (`restaurant-backend`)

- **Analytics**: `AdminAnalyticsService` + `AdminAnalyticsController` with
  overview KPIs, sales series/previous-period comparison, top/least items,
  payment-method and fulfilment breakdowns, customer summaries and a safe
  payment list. All figures come from persisted records.
- **Inventory & purchasing**: `GroceryItem`, `InventoryTransaction`, `Supplier`,
  `Purchase`, `PurchaseItem` entities; stock movements validated against
  negative stock and written to a ledger; low-stock/expiry alerts; supplier
  balances; purchase receiving increases stock; supplier payments tracked.
- **HR**: `Employee`, `Attendance`, `Payroll`, `SalaryAdvance` entities;
  attendance upserts with worked-hours/overtime computation; payroll generation
  with configurable allowances, overtime pay, absence policy and FIFO advance
  recovery; payslips can be marked paid.
- **Audit trail**: `AuditLog` entity + `AuditLogService`, written by inventory,
  purchasing, HR and payroll operations and exposed at `/api/admin/audit-logs`.
- **CSV reports**: sales, inventory valuation, payroll register and attendance
  downloads with `Content-Disposition` attachment headers.
- **Order fulfilment**: `OrderFulfilment` (DINE_IN/DELIVERY/PICKUP), nullable
  table, delivery address/coordinates/fee on `Order`; delivery orders are priced
  server-side and create a linked dispatch record. Flyway
  `V4__order_fulfilment.sql` keeps existing databases compatible.
- **Restaurant management**: `PUT /api/restaurants/{id}` to update details and
  pickup coordinates; `GET /api/restaurants/{id}/pickup-point`.
- **Pricing**: `DeliveryPricingService` + `/api/delivery-pricing/quote` using the
  actual road-route distance and fully configurable fee rules.
- **Shared infrastructure**: `RestaurantPickupPointResolver`,
  `ApiExceptionHandler`, `ResourceNotFoundException`, `MonthPeriod`.
- New unit tests for inventory, purchasing, attendance, payroll, analytics and
  CSV reports.

### Frontend (`resteaz-web`)

- **Admin application shell**: `app/admin/layout.tsx` + `AdminShell` with a
  collapsible responsive sidebar covering every requested section. The global
  header/navigation was removed from the root layout; the customer app keeps its
  own header.
- **Admin pages**: Overview, Sales & Revenue, Orders, Restaurants & Branches,
  Kitchen Display, Inventory & Grocery, Suppliers & Purchases, Employees,
  Attendance, Salary & Payroll, Delivery Management, Customers, Payments,
  Reports, Settings and Audit Logs. Existing Tables & QR and Menu pages now live
  inside the shell. Offers & Discounts is marked "Soon" (no backend module).
- **Design system**: `components/admin/ui.tsx` (cards, stat cards, badges,
  tables, modals, fields, empty/error/loading states) and a dependency-free SVG
  bar chart.
- **Delivery board**: MapLibre map with route geometry, dispatch status
  controls, courier assignment and route recalculation.
- **Customer delivery integration**: interactive OSM map, map-based destination
  selection, backend route preview and fee breakdown in the tray, delivery and
  pickup checkout, and KDS rendering for table-less orders.
- **API clients**: `lib/adminApi.ts`, `lib/adminTypes.ts`; fixed the API wrapper
  to handle empty successful responses (the known delete bug).
- **Tests**: Vitest setup with delivery helper tests.
- Dependencies: `maplibre-gl`, `vitest`, `@types/node` 24.

### Verification

- Backend: **85 tests passing** (`.\mvnw.cmd test`).
- Frontend: **7 Vitest tests**, `npx tsc --noEmit`, `npm run build` (22 routes)
  and `npm run lint` (0 errors, advisory warnings only) all pass.
- Browser end-to-end (real UI + PostgreSQL): admin overview/sales, inventory
  item + stock movement, employee + attendance + payroll + mark paid, delivery
  board with map, delivery order #41 (₹20 fee, 498 m route, linked delivery
  #10), pickup order #42 and dine-in order #43.
- Demo recordings captured from the running app:
  `demo-videos/resteaz-admin-demo.mkv` and
  `demo-videos/resteaz-customer-demo.mkv`. MP4 conversion is blocked because
  ffmpeg is not installed; the exact conversion command is documented in
  `demo-videos/README.md`.

### Still incomplete (tracked honestly)

- Authentication/role-based access control.
- Table sessions, occupancy reset and bill settlement.
- WebSocket push (views poll), per-item KDS preparation, offers/discounts.
- OSM PBF import (XML only), geocoding, PDF/Excel report formats.

## 2026-12-07 15:03 (+05:30) - Full-stack delivery experience: OSM map, pricing and fulfilment

### Frontend (`resteaz-web`)

- **Interactive map** (`components/DeliveryMap.tsx`): MapLibre GL JS with
  OpenStreetMap raster tiles, pickup/destination markers, backend route
  geometry, viewport road-network overlay, click-to-select destination,
  zoom/pan controls and fit-to-route. The MapLibre worker is served from
  `public/maplibre/maplibre-gl-worker.mjs` (Turbopack does not emit it).
- **Delivery panel** (`components/DeliveryPanel.tsx`): pickup restaurant
  selector, address input, map-based destination selection with coordinate
  display, backend route preview (distance, ETA, provider), delivery fee
  breakdown, and an active-delivery tracker showing status/courier with route
  recalculation.
- **Delivery checkout** (`app/page.tsx`): delivery and pickup modes are now
  functional instead of disabled. The tray shows the delivery fee breakdown and
  the shared payment section works for all fulfilment types. The KDS renders
  delivery/pickup orders that have no table.
- **Order tracking** (`app/order/[orderId]/page.tsx`): shows fulfilment type,
  delivery address and delivery fee.
- **API client** (`lib/api.ts`): typed routing, road-network, delivery and
  pricing clients plus delivery-aware order types.
- **Helpers/tests** (`lib/delivery.ts`, `lib/delivery.test.ts`): coordinate
  validation, distance/duration/currency formatting and route bounds.
- Dependencies: `maplibre-gl` 6.21.0; dev `vitest` 5.1.2 and `@types/node` 24.
- Docs: `README.md` delivery-map section and `GEOCODING.md` (geocoding is
  intentionally not implemented; integration design documented separately).

### Backend (`restaurant-backend`)

- **`DeliveryPricingService`**: configurable base fee, included distance,
  per-kilometer fee, minimum charge and free-delivery subtotal threshold,
  calculated from the actual road-route distance. Exposed as
  `POST /api/delivery-pricing/quote`.
- **`RestaurantPickupPointResolver`**: shared pickup-origin resolution for
  delivery and pricing; exposed as `GET /api/restaurants/{id}/pickup-point`.
- **Order fulfilment**: `OrderFulfilment` (DINE_IN/DELIVERY/PICKUP), nullable
  table, delivery address/coordinates/fee; `OrderService` validates each mode,
  prices delivery server-side, and creates a linked delivery record. Flyway
  `V4__order_fulfilment.sql` keeps existing databases compatible.
- **Road-network viewport API**: `GET /api/routing/network` accepts a bounding
  box; repositories gained bbox queries.
- Configuration: `DELIVERY_BASE_FEE`, `DELIVERY_INCLUDED_KM`,
  `DELIVERY_PER_KM_FEE`, `DELIVERY_MINIMUM_FEE`, `DELIVERY_FREE_ABOVE_SUBTOTAL`.
- Docs: `README.md` sections for the pricing API and order fulfilment.

### Verification

- Backend: **68 tests**, 0 failures (`.\mvnw.cmd test`).
- Frontend: **7 Vitest tests**, `npx tsc --noEmit`, and `npm run build` all pass.
- Browser end-to-end: the delivery tab rendered OSM tiles and MapLibre controls;
  map selection produced a backend route and ₹20 fee quote; a delivery order
  was placed; the active-delivery tracker showed `EN_ROUTE` with courier details;
  route recalculation succeeded with no console errors.

### Notes / next steps

- Address geocoding is not implemented; see `resteaz-web/GEOCODING.md`.
- OSM raster tiles are for development; use a compliant/self-hosted tile
  provider in production.

## 2026-12-07 12:56 (+05:30) - OpenStreetMap import for real-world delivery maps

### Backend (`restaurant-backend`)

- **`OsmRoadNetworkImporter`** (`service/routing`): streaming StAX parser for
  OpenStreetMap `.osm` XML extracts (no new dependency). Imports drivable
  highways only, honors `maxspeed` (km/h, mph, walk), `oneway=yes/-1`,
  `junction=roundabout`, skips footways/cycleways/steps and
  `access=no/private` roads, and applies Indian-urban speed defaults per
  highway class. Shares OSM nodes across ways so the graph is connected.
- **`OsmImportRunner`**: imports at startup when `OSM_IMPORT_FILE` is set.
  Skips when a network already exists unless `OSM_IMPORT_REPLACE=true`.
- **Demo seeding guard**: `RoadNetworkSeeder` never mixes the demo grid with a
  configured OSM import.
- **Viewport filtering**: `GET /api/routing/network` accepts
  `minLatitude/minLongitude/maxLatitude/maxLongitude` (all four together) to
  return only the visible map area; `RoadNodeRepository` and
  `RoadEdgeRepository` gained bounding-box queries.
- **Configuration**: `OSM_IMPORT_FILE`, `OSM_IMPORT_REPLACE` added to
  `application.properties` and `.env.example`.

This makes the routing engine usable with a real Mumbai (or any India/global)
OSM extract instead of only the seeded demo grid. The parser reads `.osm`
XML; `.osm.pbf` extracts are converted with osmium first.

### Tests

- `OsmRoadNetworkImporterTest` (4 tests) - drivable-way filtering, one-way
  reversal, replace behavior and maxspeed parsing.
- `DeliveryRoutingFlowTest` extended with a bounding-box query test (now 3
  tests).
- Full suite: **60 tests passing** on Java 25 / Spring Boot 4.0.8.

### Follow-ups

- Optional OSM PBF support (requires an OSM library) if XML conversion is not
  practical.
- An authenticated admin endpoint for on-demand imports instead of startup-only
  configuration.

## 2026-12-07 12:46 (+05:30) - Delivery maps with shortest-path routing and ETA

### Backend (`restaurant-backend`)

- **Road-network domain model** (`entity/RoadNode`, `entity/RoadEdge`): junctions
  with coordinates and directed/bidirectional road segments carrying distance in
  meters and a speed limit in km/h, mapped to `road_nodes` / `road_edges`.
- **Routing engine** (`service/routing`):
  - `RoutingGraph` - in-memory adjacency graph with nearest-junction snapping
    using haversine distance.
  - `ShortestPathRouter` - Dijkstra search optimized either for
    `SHORTEST_DISTANCE` or `FASTEST_TIME`, returning the node/edge path with both
    distance and duration.
  - `GeoUtils` - haversine distance, initial bearing and signed turn helpers.
  - `RoutingProvider` interface + `LocalGraphRoutingProvider` (default) with a
    cached graph, configurable traffic factor and turn-by-turn leg merging.
  - `RoadNetworkSeeder` - seeds a demo 4x4 road grid around Bengaluru
    (12.9716, 77.5946) when the network is empty; can be disabled.
- **Delivery management** (`entity/Delivery`, `DeliveryStatus`,
  `DeliveryRoutePoint`, `service/DeliveryService`): deliveries optionally linked
  to an order, with destination, courier, status lifecycle, planned distance,
  ETA and an ordered route-geometry snapshot stored in `delivery_route_points`.
- **Restaurant coordinates**: `Restaurant` now has optional `latitude` /
  `longitude` used as the delivery origin, falling back to configuration.
- **REST APIs**:
  - `POST /api/routing/route` - shortest/fastest route preview with map geometry
    and turn instructions.
  - `GET /api/routing/network` - road nodes and edges for map rendering.
  - `POST /api/deliveries`, `GET /api/deliveries/{id}`,
    `GET /api/deliveries/order/{orderId}`,
    `GET /api/deliveries/restaurant/{restaurantId}`,
    `GET /api/deliveries/active`,
    `PATCH /api/deliveries/{id}/status`,
    `POST /api/deliveries/{id}/recalculate`.
- **Configuration** (`application.properties`, `.env.example`):
  `ROUTING_PROVIDER`, `ROUTING_TRAFFIC_FACTOR`, `ROUTING_SEED_DEMO_NETWORK`,
  `DELIVERY_ORIGIN_LATITUDE`, `DELIVERY_ORIGIN_LONGITUDE`.
- **Documentation**: delivery/routing API reference added to
  `restaurant-backend/README.md`.

### Tests

- `ShortestPathRouterTest` (7 tests) - shortest vs fastest path divergence,
  one-way roads, unreachable destinations, snapping and invalid edges.
- `GeoUtilsTest` (3 tests) - distance, bearing turns and compass directions.
- `DeliveryServiceTest` (8 tests) - route snapshot, restaurant origin,
  duplicate/cancelled order guards, status transitions and courier rules.
- `RoutingControllerTest` (3 tests) - HTTP route preview, validation and
  unreachable-route status code.
- `DeliveryRoutingFlowTest` (2 tests, PostgreSQL-backed) - persists a delivery
  with its route geometry, dispatches it, and plans a route over the seeded
  network.

Full suite: **55 tests passing** (`.\mvnw.cmd test`) on Java 25 / Spring Boot 4.0.8.

### Follow-ups

- Wire the existing delivery tab in `resteaz-web` to these APIs and render
  `geometry` on a map.
- Replace the demo road grid with real road data, or implement an external
  `RoutingProvider` (OSRM/GraphHopper) for production-grade maps.
