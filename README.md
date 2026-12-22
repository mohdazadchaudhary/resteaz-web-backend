# resteaz-web-backend

## Customer ordering API

The customer flow uses the scanned table QR token as the authoritative table context:

1. `GET /api/tables/{qrToken}` validates the QR and returns the table and its restaurant.
2. `GET /api/categories` and `GET /api/menu` provide category and item data, including category/item availability, prices, and image URLs.
3. The client keeps the QR token for the checkout session and submits it with the order. It must generate one stable `idempotencyKey` per checkout and reuse that key for retries.
4. `POST /api/orders` creates the order and its items. The server resolves restaurant and table from the QR token and calculates prices from the current menu; required `restaurantId` and `tableId` values are checked against that QR context.
5. The response contains the order ID, table, item quantities/prices, total, and initial `PENDING` status. `GET /api/orders/{id}` returns the current confirmation/status.

Example order body:

```json
{
  "qrToken": "scanned-table-token",
  "idempotencyKey": "client-generated-checkout-uuid",
  "restaurantId": 7,
  "tableId": 12,
  "items": [
    { "menuItemId": 21, "quantity": 2 }
  ]
}
```

Invalid or inactive QR/table/restaurant context, empty carts, invalid quantities, and unavailable items are rejected. `restaurantId` and `tableId` must match the scanned QR context. Repeating an identical request with the same idempotency key returns the original order; reusing the key for a different table or cart is rejected.

## Menu add-ons

`GET /api/add-ons` lists reusable extras. `POST /api/add-ons` creates one with `name`, `price`, optional `description`, and optional `available`; `PUT /api/add-ons/{id}` updates it. Menu item create/update requests accept `addOns: [{ "id": 3 }]` to associate existing extras, or new add-on fields to create and attach an extra. Sending an empty list removes all associations from that menu item.

Order item requests can optionally include `addOns: [{ "addOnId": 3, "quantity": 1 }]`. The order API verifies the add-on is available and associated with that menu item, gets its price from the database, and stores a name/price snapshot with the ordered item. Item and order totals include add-ons, while existing orders retain their original add-on names and prices.

## Menu item images

Menu items keep their image URL in the existing `imageUrl` field. Set `MENU_IMAGE_STORAGE_DIR` to a persistent writable directory for uploaded images; when unset, uploads are stored in `uploads/menu-items` under the backend working directory. `POST /api/menu/images` accepts a multipart `file` (JPEG, PNG, or GIF, up to 5 MB) and returns an `imageUrl` such as `/uploads/menu-items/{generated-name}.png`. The URL can then be sent through the existing menu-item create/update API. Menu-item URLs supplied directly must use HTTP or HTTPS.

This project has no cloud image-storage integration. The local directory is appropriate for a single backend instance with persistent disk; deployments with multiple or ephemeral instances should mount shared persistent storage or migrate this endpoint to managed object storage.

## Order management APIs

Orders start as `PENDING` (the placed state). Checkout accepts `paymentMethod` as `COUNTER` or `UPI`; omitted values default to `COUNTER` for existing QR clients. Counter orders have payment status `PENDING` and are immediately visible to KDS. UPI orders use the configured payment provider and are visible to KDS only after payment succeeds. Failed UPI attempts remain persisted but are excluded from the kitchen queue until retried successfully.

The active provider defaults to the demo-only mock. `.env.example` lists the environment variables to set for deployment (Spring Boot reads the process environment; it does not load this template file). To simulate UPI outcomes, set `PAYMENT_MOCK_OUTCOME=SUCCESS` or `PAYMENT_MOCK_OUTCOME=FAILED`; checkout may also send `demoPaymentOutcome` while the mock provider is active. Mock references and signatures are prefixed with `DEMO_` and never represent a real payment. No Razorpay API calls are made. `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` are empty configuration placeholders; the real provider is only a scaffold and must be implemented before selecting `PAYMENT_PROVIDER=razorpay`.

For UPI, `POST /api/orders` first creates the pending order with the server-priced total, then `POST /api/payments/orders/{id}` creates the first payment attempt. `POST /api/orders/{id}/payment/retry` retries a failed attempt without creating another order. Both payment endpoints accept `{"demoPaymentOutcome":"SUCCESS"}` or `{"demoPaymentOutcome":"FAILED"}` in mock mode. Counter checkout creates its pending payment record with the order and never calls a provider. Payment records are persisted in `payments`; order responses include payment method and latest provider/payment result.

Allowed order status changes are `PENDING → CONFIRMED → PREPARING → READY → COMPLETED`; cancellation is allowed only from `PENDING` or `CONFIRMED`. `COMPLETED` represents served orders.

* `GET /api/orders/restaurant/{restaurantId}` returns a restaurant's orders for the kitchen display.
* `GET /api/orders/table/{tableId}` returns the order history for a table.
* `PATCH /api/orders/{id}/status` accepts `{"status":"CONFIRMED"}` and enforces forward lifecycle transitions.
* `POST /api/orders/{id}/cancel` cancels an order when cancellation is still allowed.

### Kitchen item preparation and priority

* `PATCH /api/orders/{orderId}/items/{itemId}/status` accepts
  `{"status":"PREPARING"}` or `{"status":"READY"}`. Transitions are forward-only
  (`PENDING → PREPARING/READY`, `PREPARING → READY`). When every item of a
  `PREPARING` order is ready, the order becomes `READY`; marking an order
  `READY` marks all of its items ready.
* `PATCH /api/orders/{id}/priority` accepts
  `{"priority":"NORMAL" | "HIGH" | "URGENT"}`. The kitchen board sorts by
  priority, then by age.

Both endpoints require a staff role (`ADMIN`, `MANAGER` or `KITCHEN`).

Order responses include creation/update timestamps, payment status, optional customer name/phone, table details, item quantity and server-priced unit/subtotal snapshots, and the order total. The customer tracking page polls the order API, while the manager KDS at `/admin/orders` refreshes the restaurant queue automatically.

## Delivery maps, shortest-path routing and ETA

Delivery routes are planned over a road network stored in PostgreSQL (`road_nodes` junctions and `road_edges` road segments) using Dijkstra's algorithm. Two optimization goals are supported:

* `SHORTEST_DISTANCE` minimizes travelled meters.
* `FASTEST_TIME` minimizes travel seconds using each road's speed limit.

Every route reports both distance and duration, plus the snapped junctions, an ordered geometry (for drawing the polyline on a map) and per-road legs with turn instructions. A configurable traffic factor multiplies the ETA without changing the chosen path. The routing engine sits behind a `RoutingProvider` interface, so an external engine (OSRM, GraphHopper or a hosted maps API) can be plugged in later without changing the delivery API.

On first start, a demo 4x4 road grid around Bengaluru (12.9716, 77.5946) is seeded when `road_nodes` is empty. Replace it with real junctions/segments in those tables, or disable seeding with `ROUTING_SEED_DEMO_NETWORK=false`. A restaurant's `latitude`/`longitude` are used as the delivery origin; when unset, the configured fallback origin is used.

| Property | Environment variable | Default |
| --- | --- | --- |
| `app.routing.provider` | `ROUTING_PROVIDER` | `local` |
| `app.routing.traffic-factor` | `ROUTING_TRAFFIC_FACTOR` | `1.0` |
| `app.routing.seed-demo-network` | `ROUTING_SEED_DEMO_NETWORK` | `true` |
| `app.routing.osm-import-file` | `OSM_IMPORT_FILE` | empty (disabled) |
| `app.routing.osm-import-replace` | `OSM_IMPORT_REPLACE` | `false` |
| `app.delivery.default-origin-latitude` | `DELIVERY_ORIGIN_LATITUDE` | `12.9716` |
| `app.delivery.default-origin-longitude` | `DELIVERY_ORIGIN_LONGITUDE` | `77.5946` |
| `app.delivery.pricing.base-fee` | `DELIVERY_BASE_FEE` | `20` |
| `app.delivery.pricing.included-kilometers` | `DELIVERY_INCLUDED_KM` | `2` |
| `app.delivery.pricing.per-kilometer-fee` | `DELIVERY_PER_KM_FEE` | `8` |
| `app.delivery.pricing.minimum-fee` | `DELIVERY_MINIMUM_FEE` | `20` |
| `app.delivery.pricing.free-delivery-subtotal` | `DELIVERY_FREE_ABOVE_SUBTOTAL` | `0` (disabled) |

### Importing real OpenStreetMap data (Mumbai, any India region)

The routing engine works anywhere in the world because it uses latitude/longitude
and haversine distances. Load a real map by pointing `OSM_IMPORT_FILE` at an
OpenStreetMap **`.osm` XML** extract:

1. Get an extract (for example a Mumbai or Maharashtra extract from Geofabrik or
   the OSM website export). Both `.osm` XML and `.osm.pbf` are accepted directly;
   PBF files are streamed through Osmosis with the same import rules.
2. Configure the backend (PowerShell example):

```powershell
$env:OSM_IMPORT_FILE = "D:\osm\mumbai.osm"
$env:OSM_IMPORT_REPLACE = "true"          # first import: replace the demo grid
$env:DELIVERY_ORIGIN_LATITUDE = "19.0760" # restaurant pickup point
$env:DELIVERY_ORIGIN_LONGITUDE = "72.8777"
```

3. Restart the backend. The import runs once at startup and logs the number of
   ways, nodes and edges. Demo seeding is skipped automatically when an OSM file
   is configured.

What is imported:

* Only motor-vehicle highways (`motorway`, `trunk`, `primary`, `secondary`,
  `tertiary`, `unclassified`, `residential`, `living_street`, `service`, `road`
  and their `_link` variants). Footways, cycleways, steps and pedestrian paths
  are skipped.
* `maxspeed` is honored (`50`, `50 km/h`, `30 mph`, `walk`); otherwise sensible
  Indian-urban defaults apply per highway type (for example primary 50 km/h,
  residential 20 km/h).
* `oneway=yes/-1` and `junction=roundabout` are honored.
* `access=no/private` ways are skipped unless `motor_vehicle=yes`.

Notes: the built-in parser reads `.osm` XML only (no extra dependency). Full
India extracts are very large - import a city or state extract and raise the JVM
heap if needed. After the first import, set `OSM_IMPORT_FILE` back to empty (or
leave `OSM_IMPORT_REPLACE=false`) so startup does not re-import.

### Routing API

* `POST /api/routing/route` plans a route between two coordinates:

```json
{
  "originLatitude": 12.9716,
  "originLongitude": 77.5946,
  "destinationLatitude": 12.9782,
  "destinationLongitude": 77.6012,
  "preference": "FASTEST_TIME"
}
```

The response contains `distanceMeters`, `durationSeconds`, `legs` (with `instruction`, `roadName` and per-leg distance/time), `geometry` (ordered `{latitude, longitude}` points), snapped origin/destination and the provider name. `preference` is optional and defaults to `SHORTEST_DISTANCE`. Invalid coordinates return `400`; an unreachable destination returns `422`.

* `GET /api/routing/network` returns all road nodes and edges for map rendering.
  Pass all four of `minLatitude`, `minLongitude`, `maxLatitude`, `maxLongitude`
  to limit the response to the current map viewport:

### Delivery API

* `POST /api/deliveries` creates a delivery, plans its route and snapshots the result. Supply either `orderId` (the restaurant is derived from the order) or `restaurantId`:

```json
{
  "orderId": 15,
  "destinationAddress": "42 Main Street",
  "destinationLatitude": 12.9782,
  "destinationLongitude": 77.6012,
  "routePreference": "SHORTEST_DISTANCE",
  "courierName": "Ravi",
  "courierPhone": "9999999999"
}
```

Providing a courier creates the delivery as `ASSIGNED`; otherwise it starts as `PENDING`.
* `GET /api/deliveries/{id}` and `GET /api/deliveries/order/{orderId}` return one delivery.
* `GET /api/deliveries/restaurant/{restaurantId}` and `GET /api/deliveries/active` list deliveries.
* `PATCH /api/deliveries/{id}/status` advances the lifecycle and optionally sets courier details: `{"status":"EN_ROUTE","courierName":"Ravi","courierPhone":"9999999999"}`. Allowed transitions are `PENDING → ASSIGNED → EN_ROUTE → PICKED_UP → DELIVERED`, with `CANCELLED` possible from any non-terminal state. A courier name is required before assignment, and `dispatchedAt`/`deliveredAt` are recorded automatically.
* `POST /api/deliveries/{id}/recalculate` re-plans the route for an active delivery using the current road network and traffic factor.

Delivery responses include the planned distance, ETA in seconds and minutes, route geometry, routing provider, courier details and status timestamps. The route snapshot is stored with the delivery (`delivery_route_points`), so it remains stable while the courier is on the road.

### Delivery pricing API

`POST /api/delivery-pricing/quote` returns the delivery fee for a destination. The fee is always derived from the actual road-route distance produced by the routing engine, never from straight-line distance:

```json
{
  "restaurantId": 7,
  "destinationLatitude": 19.1197,
  "destinationLongitude": 72.9051,
  "orderSubtotal": 450
}
```

The response contains `distanceMeters`, `distanceKilometers`, `durationSeconds`, `estimatedMinutes`, `baseFee`, `includedKilometers`, `billableKilometers`, `additionalDistanceFee`, `discount`, `finalFee`, `currency` and `routingProvider`. The fee is `max(minimumFee, baseFee + billableKm × perKmFee) - discount`, where `billableKm = max(0, distanceKm - includedKm)`. The optional `orderSubtotal` enables the free-delivery threshold. All money values are INR with two decimals.

The restaurant pickup point is resolved from its `latitude`/`longitude`, or from the configured fallback origin. `GET /api/restaurants/{id}/pickup-point` exposes the resolved coordinate for map clients.

### Order fulfilment: dine-in, delivery and pickup

`POST /api/orders` accepts `fulfilment`:

* `DINE_IN` (default) - unchanged behavior: requires the scanned table QR token and matching `tableId`/`restaurantId`.
* `DELIVERY` - requires `restaurantId`, `deliveryAddress`, `deliveryLatitude` and `deliveryLongitude`. The server prices the delivery fee with the pricing engine, adds it to the order total and creates a linked delivery (with route snapshot) for dispatch.
* `PICKUP` - requires `restaurantId`; no table, address or delivery fee.

Delivery order example:

```json
{
  "idempotencyKey": "client-generated-checkout-uuid",
  "restaurantId": 7,
  "fulfilment": "DELIVERY",
  "paymentMethod": "COUNTER",
  "deliveryAddress": "Bandra West, Mumbai",
  "deliveryLatitude": 19.0607,
  "deliveryLongitude": 72.8362,
  "items": [
    { "menuItemId": 21, "quantity": 2 }
  ]
}
```

Order responses now include `fulfilment`, `deliveryAddress`, `deliveryLatitude`, `deliveryLongitude` and `deliveryFee`; `tableId`/`tableNumber` are null for delivery and pickup orders. Idempotency compares the fulfilment, restaurant, table (dine-in) or destination (delivery), payment method and items.

## Authentication & RBAC

Staff authenticate with `POST /api/auth/login` and receive an opaque bearer token:

```json
{ "username": "admin", "password": "admin123" }
```

Send `Authorization: Bearer <token>` on protected requests. `GET /api/auth/me`
returns the current user and `POST /api/auth/logout` revokes the token. Only the
SHA-256 hash of a token is stored; tokens expire after `AUTH_TOKEN_TTL_HOURS`
(default 12).

| Role | Access |
|---|---|
| `ADMIN` | Everything, including employees, attendance, payroll, audit logs and staff users |
| `MANAGER` | Operations: analytics, orders, menu, tables, restaurants, inventory, purchases, delivery, reports |
| `KITCHEN` | Kitchen queue and order status transitions |

The first admin is created from `ADMIN_USERNAME` / `ADMIN_PASSWORD` at startup.
Additional staff accounts are managed through `/api/admin/users` (ADMIN only) or
Admin → Settings in the frontend:

* `GET /api/admin/users` - list staff accounts.
* `POST /api/admin/users` - create (`username`, `password` min. 8 chars, `role`).
* `PATCH /api/admin/users/{id}` - change `role` and/or `active`.
* `DELETE /api/admin/users/{id}` - revoke sessions and delete the account. The
  API refuses self-deletion and removal of the last active admin.

Customer endpoints (menu, tables, placing orders, payment initiation, order
tracking, routing and pricing previews) stay public. Admin APIs and staff
mutations (menu/table/category/add-on/restaurant writes, order status/cancel,
delivery mutations) require a token.

> Development default: `admin` / `admin123`. Set `ADMIN_PASSWORD` before
> deploying. Customer accounts, password reset and MFA are not implemented.

## Admin ERP APIs

The admin console calls endpoints under `/api/admin/**`. Responses are JSON unless noted. Errors use `400` (invalid input), `404` (missing record), `409` (business conflict) or `503` (routing/network unavailable) via `ApiExceptionHandler`.

### Analytics

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/admin/analytics/overview` | KPI cards: today's and monthly revenue, orders, pending/completed, average order value, tables, active deliveries, customers, monthly expenses, estimated net profit |
| GET | `/api/admin/analytics/sales?from=YYYY-MM-DD&to=YYYY-MM-DD` | Revenue and order series, previous-period comparison, top/least items, payment-method and fulfilment breakdowns (max 366 days) |
| GET | `/api/admin/analytics/customers` | Customers grouped by phone with order count, lifetime spend and last order |
| GET | `/api/admin/analytics/payments` | Safe payment list (no provider signature) |

Revenue counts non-cancelled orders whose payment succeeded or that were completed. Expenses are received purchases in the month plus payroll marked paid; net profit is an estimate.

### Inventory and purchasing

| Method | Endpoint | Purpose |
|---|---|---|
| GET/POST | `/api/admin/inventory` | List/create grocery items |
| PUT/DELETE | `/api/admin/inventory/{id}` | Update/deactivate an item |
| POST | `/api/admin/inventory/{id}/transactions` | Record a stock movement (`PURCHASE`, `CONSUMPTION`, `ADJUSTMENT`, `WASTAGE`, `TRANSFER_IN`, `TRANSFER_OUT`) |
| GET | `/api/admin/inventory/transactions?itemId=` | Stock ledger, newest first |
| GET | `/api/admin/inventory/summary` | Active items, low stock, expiring, stock value, movements today |
| GET/POST | `/api/admin/suppliers` | List/create suppliers |
| PUT | `/api/admin/suppliers/{id}` | Update a supplier |
| GET/POST | `/api/admin/purchases` | List/create purchases (receiving adds stock and updates the supplier balance) |
| GET | `/api/admin/purchases/{id}` | Purchase details |
| POST | `/api/admin/purchases/{id}/payments` | Record a supplier payment |

Stock movements are rejected if they would take stock below zero. Every movement is written to `inventory_transactions` in the same transaction.

### Employees, attendance and payroll

| Method | Endpoint | Purpose |
|---|---|---|
| GET/POST | `/api/admin/employees` | List/create employees |
| GET/PUT | `/api/admin/employees/{id}` | Read/update an employee |
| PATCH | `/api/admin/employees/{id}/status` | Set `ACTIVE`, `ON_LEAVE` or `INACTIVE` |
| GET/POST | `/api/admin/attendance` | List (filter `employeeId`, `month=YYYY-MM`) or record/upsert one day |
| GET | `/api/admin/attendance/summary?employeeId=&month=` | Present/absent/leave/half-day counts, overtime and worked hours |
| GET | `/api/admin/payroll?month=` | Payslips |
| GET | `/api/admin/payroll/{id}` | One payslip |
| GET | `/api/admin/payroll/summary?month=` | Gross, net, pending and paid totals |
| GET | `/api/admin/payroll/overview` | HR KPI summary and recent payslips |
| POST | `/api/admin/payroll/generate` | Generate payroll for all active employees or one (`employeeId`) |
| POST | `/api/admin/payroll/{id}/pay` | Mark a payslip paid |
| GET/POST | `/api/admin/payroll/advances` | List/record salary advances |

Payroll is idempotent per employee/month. Allowances (`PAYROLL_ALLOWANCE_PERCENT`), overtime pay (`PAYROLL_OVERTIME_HOURLY_RATE`) and absence deductions (`PAYROLL_ABSENCE_DEDUCTION_PER_DAY`) are zero unless configured. Advances are recovered FIFO when the full advance fits in the payable amount.

### Reports and audit

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/admin/reports/sales.csv?from=&to=` | Orders CSV |
| GET | `/api/admin/reports/inventory.csv` | Inventory valuation CSV |
| GET | `/api/admin/reports/payroll.csv?month=` | Payroll register CSV |
| GET | `/api/admin/reports/attendance.csv?employeeId=&month=` | Attendance CSV |
| GET | `/api/admin/audit-logs?entityType=&limit=` | Administrative audit trail |

Every report is also available as PDF and Excel: append `.pdf` or `.xlsx` to the
sales, inventory, payroll or attendance report paths (same query parameters). PDF
is generated with OpenPDF and Excel with fastexcel from the same report table.

Reports return `text/csv` with a `Content-Disposition` attachment header.

### Table sessions and billing

A dine-in order automatically joins (or opens) the table's active session, so
multiple customers at one table share one bill.

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/tables/{qrToken}/session` | Public bill summary for the scanned table |
| POST | `/api/tables/{qrToken}/request-bill` | Customer asks staff for the bill |
| GET | `/api/admin/table-sessions?activeOnly=` | List sessions |
| GET | `/api/admin/table-sessions/{id}` | Session with order lines and totals |
| GET | `/api/admin/table-sessions/table/{tableId}/current` | Current session for a table |
| POST | `/api/admin/table-sessions/{id}/request-bill` | Mark the bill requested |
| POST | `/api/admin/table-sessions/{id}/settle` | Settle the bill (`paymentMethod`, optional `reference`) |
| POST | `/api/admin/table-sessions/{id}/settle-orders` | Split the bill: settle selected `orderIds` |
| POST | `/api/admin/table-sessions/{id}/transfer` | Move the session and its orders to another free table (`targetTableId`) |
| POST | `/api/admin/table-sessions/{id}/cancel` | Close an empty session |

Settlement records a `TABLE_SETTLEMENT` payment for each unpaid order, marks
the session `SETTLED` and frees the table. Partial settlement (`settle-orders`)
closes the session only when every active order is paid. It is rejected while a
UPI payment is pending, and a session with active orders cannot be cancelled.
Transferring moves the session and its orders to another free, active table.

### Offers and discounts

| Method | Endpoint | Purpose |
|---|---|---|
| GET/POST | `/api/admin/offers` | List/create offers |
| GET/PUT/DELETE | `/api/admin/offers/{id}` | Read/update/delete (delete only without redemptions) |
| PATCH | `/api/admin/offers/{id}/status` | Activate/deactivate |
| POST | `/api/offers/validate` | Public checkout preview |

Validation request:

```json
{"code":"WELCOME10","orderSubtotal":500,"deliveryFee":0,"fulfilment":"DINE_IN"}
```

The response reports `valid`, the offer name/type, the computed
`discountAmount` and a human-readable `message`. Order creation accepts
`offerCode` and returns `offerCode`, `offerName` and `discountAmount`. Rules:
the offer must be active and in date, under its usage limit, above the minimum
order, and valid for the order fulfilment; percentage discounts respect the
maximum cap and free-delivery offers require a delivery fee.

### Geocoding

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/api/geocoding/search?query=&limit=` | Forward geocode an address (limit 1-10, default 5) |
| GET | `/api/geocoding/reverse?latitude=&longitude=` | Reverse geocode a coordinate |

The provider is pluggable (`app.geocoding.provider`, Nominatim by default) and
configured with `GEOCODING_BASE_URL` and `GEOCODING_USER_AGENT`. Respect the
provider's usage policy; self-host or use a commercial provider in production.
Set `GEOCODING_ENABLED=false` to disable it - the delivery UI then falls back to
map selection.

### Realtime order events

Staff clients subscribe to `ws://localhost:8080/ws/orders?token=<bearer token>`.
The handshake is rejected without a valid token. Messages are JSON:

```json
{"type":"ORDER_UPDATED","orderId":65,"restaurantId":1,"status":"READY",
 "paymentStatus":"SUCCESS","fulfilment":"DINE_IN","occurredAt":"2026-12-21T10:40:00"}
```

`type` is `ORDER_CREATED` or `ORDER_UPDATED`. Clients refetch order data on
receipt; the payload intentionally contains no customer text. Polling the REST
API remains a valid fallback.

Customer tracking uses a separate public socket:
`ws://localhost:8080/ws/deliveries?orderId=<orderId>`. It receives
`DELIVERY_UPDATED` messages (`deliveryId`, `orderId`, `status`, `occurredAt`) for
that order only. Like the public order-tracking REST endpoint, it is keyed by
order id and has no customer login.

### Security limitation

There is no authentication or role-based access control yet; `/api/admin/**` is currently open like the rest of the API. This is tracked as a high-priority gap in `SYSTEM_AUDIT.md` and the admin Settings page.