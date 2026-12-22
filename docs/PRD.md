# RestEaz Product Requirements Document (PRD)

| Field | Value |
|---|---|
| Product | RestEaz - restaurant management, QR ordering and delivery platform |
| Version | 1.0 |
| Date | 2026-12-14 |
| Owner | Product / Engineering (RestEaz team) |
| Status | Living document - some capabilities are shipped, some planned |
| Related documents | `SYSTEM_AUDIT.md`, `IMPLEMENTATION_REPORT.md`, `TEST_REPORT.md`, `UPDATES.md`, `PROJECT_CONTEXT.md` |

## 1. Product summary

RestEaz is a full-stack restaurant operations platform. Customers browse a
restaurant's menu and order for dine-in (by scanning a table QR code), delivery
(with an OSM road route and distance-based fee) or pickup. Staff operate the
kitchen queue, tables and QR codes, menu, deliveries and an admin ERP covering
analytics, inventory, purchasing, employees, attendance, payroll, reports and
audit logs.

The platform is a Next.js frontend, a Spring Boot backend, PostgreSQL, and a
custom OpenStreetMap routing engine (Dijkstra over an imported road graph).
There is no dependency on a commercial maps provider for routing.

## 2. Problem and opportunity

Independent restaurants juggle separate systems for ordering, kitchen tickets,
delivery, stock, staff and accounting. That creates double entry, lost orders,
invisible stock loss and no reliable business picture.

RestEaz consolidates those workflows into one product:

- One order record powers the customer, kitchen, delivery and analytics views.
- Stock, purchases, payroll and sales share one database so profit is traceable.
- Self-hosted OSM routing avoids per-request map fees and works in any region
  once an OSM extract is imported.

## 3. Goals and success metrics

### Product goals

1. Let a customer order in under two minutes from QR scan or menu open.
2. Give the kitchen a live, unambiguous ticket queue.
3. Make delivery distance, ETA and fee automatic and auditable.
4. Give the owner a trustworthy daily picture of money, stock and staff.
5. Keep every admin action permission-checked and logged.

### Success metrics

| Metric | Target |
|---|---|
| Customer order completion (add to cart → placed) | ≥ 70% |
| Median time from order placed to kitchen accepted | < 2 min |
| Delivery fee disputes | 0 (fee always reproducible from the route) |
| Stock-outs in a month | Decreasing month over month |
| Admin daily active use | Owner or manager uses the dashboard daily |
| Payroll errors requiring correction | < 1 per payroll run |
| Unauthorized admin API access | 0 (all admin routes protected) |
| Order/stock/payroll writes lost on failure | 0 (transactional) |

## 4. Personas and roles

| Persona | Needs | System role |
|---|---|---|
| Customer | Fast menu, clear prices, order status, delivery ETA and fee | Anonymous (no account yet) |
| Kitchen staff | Clear queue, order age, items, next action | `KITCHEN` |
| Manager | Orders, tables, menu, stock, suppliers, delivery, reports | `MANAGER` |
| Owner / Admin | Everything plus staff, payroll, audit and settings | `ADMIN` |
| Courier | Assigned delivery, address, route, status | Courier fields on a delivery (no login yet) |
| Supplier | Purchase orders and payment records | External party |

## 5. Functional requirements

Priorities: **P0** = required for a usable product, **P1** = expected for launch,
**P2** = later.

### 5.1 Customer ordering

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| CUS-01 | Show active restaurants with name, address and contact | P0 | Only active restaurants appear | Shipped |
| CUS-02 | Show menu with categories, search, diet filter, price, image, availability | P0 | Filters combine; unavailable items cannot be added | Shipped |
| CUS-03 | Resolve a table from a QR token and bind the order to that table | P0 | Invalid/inactive tokens are rejected; table and restaurant IDs must match the token | Shipped |
| CUS-04 | Support multiple customers ordering on one table | P1 | Each order is stored against the table; the table's order history lists all of them | Partial (history API exists) |
| CUS-05 | Cart with add/remove/quantity/add-ons | P0 | Totals update; server reprices at checkout | Shipped |
| CUS-06 | Special instructions per item | P1 | Instructions are persisted and visible to the kitchen | Not implemented |
| CUS-07 | Checkout for dine-in, delivery and pickup | P0 | Dine-in requires QR; delivery requires address + map coordinates; pickup requires a restaurant | Shipped |
| CUS-08 | Idempotent order submission | P0 | Repeating the same checkout returns the same order | Shipped |
| CUS-09 | Counter and UPI payment | P0 | Mock UPI success/failure and retry; no real gateway without credentials | Shipped (mock) |
| CUS-10 | Order confirmation and live tracking | P0 | Status page polls and shows status, items and payment | Shipped |
| CUS-11 | Order history for a customer/table | P1 | List previous orders with totals | Partial (table API) |
| CUS-12 | Persist the cart across reloads | P2 | Cart survives refresh | Not implemented |

### 5.2 Tables, QR and sessions

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| TAB-01 | Create/list/deactivate tables per restaurant | P0 | Each table has a unique QR token | Shipped |
| TAB-02 | Generate, view and download a QR code | P0 | QR encodes the table's frontend URL | Shipped |
| TAB-03 | Reactivate a table | P1 | Inactive tables can be activated again | Not implemented (API supports it, UI missing) |
| TAB-04 | Table capacity and floor/zone | P2 | Capacity stored and shown | Not implemented |
| TAB-05 | Table session and occupancy | P1 | A session groups orders; occupancy derives from open sessions | Shipped |
| TAB-06 | Bill generation and settlement | P1 | Bill totals all session orders; session closes only when settled | Shipped |
| TAB-07 | Table transfer and bill split | P2 | Staff can move a session or split a bill | Shipped (session transfer + partial settlement) |

### 5.3 Kitchen Display System (KDS)

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| KDS-01 | Show real orders only, by restaurant | P0 | Orders come from checkout, not samples | Shipped |
| KDS-02 | Columns for new/accepted/preparing/ready | P0 | Status moves through the allowed lifecycle | Shipped |
| KDS-03 | Show items, quantities, table/delivery identifier, time | P0 | Every ticket shows these | Shipped |
| KDS-04 | Preparation timer and overdue highlighting | P1 | Age increases live; overdue tickets are marked | Shipped (standalone admin KDS) |
| KDS-05 | Accept / start / ready / complete actions | P0 | Buttons respect legal transitions | Shipped |
| KDS-6 | Per-item prepared state | P2 | Individual items can be marked done | Shipped (PENDING/PREPARING/READY) |
| KDS-07 | Push updates instead of polling | P1 | New tickets appear without refresh | Shipped (WebSocket `/ws/orders`; polling fallback) |
| KDS-08 | Cancelled order handling | P0 | Cancelled tickets leave the active board | Shipped |
| KDS-09 | Priority ordering | P2 | Staff can pin or prioritize a ticket | Shipped (NORMAL/HIGH/URGENT) |

### 5.4 Delivery and maps

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| DEL-01 | Road network imported from OSM XML | P0 | Nodes and edges persisted; drivable highways only | Shipped |
| DEL-02 | Shortest-distance and fastest-time routing | P0 | Preferences return different paths when appropriate | Shipped |
| DEL-03 | Route geometry, legs, distance, ETA | P0 | Geometry renders on the map | Shipped |
| DEL-04 | Delivery fee from actual road distance | P0 | Fee uses route meters, never straight line | Shipped |
| DEL-05 | Configurable fee rules | P0 | Base, included km, per-km, minimum, free threshold | Shipped |
| DEL-06 | Delivery dispatch with courier and status lifecycle | P0 | PENDING→ASSIGNED→EN_ROUTE→PICKED_UP→DELIVERED/CANCELLED | Shipped |
| DEL-07 | Route snapshot stored with the delivery | P0 | Later network changes do not alter history | Shipped |
| DEL-08 | Customer delivery tracking page | P1 | Customer sees status, courier and ETA | Shipped (status, courier, ETA, push updates) |
| DEL-09 | Interactive map with destination selection | P0 | Click sets coordinates; address is typed | Shipped |
| DEL-10 | Import OSM PBF | P2 | PBF files accepted directly | Shipped (Osmosis) |
| DEL-11 | Geocoding of addresses | P2 | Address search returns coordinates | Shipped (Nominatim, configurable) |

### 5.5 Admin console and analytics

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| ADM-01 | Separate admin shell with sidebar | P0 | Admin experience is distinct from customer UI | Shipped |
| ADM-02 | Role-based module visibility | P0 | Kitchen sees only the kitchen; admin sees all | Shipped |
| ADM-03 | Overview KPIs from real data | P0 | Today/month revenue, orders, AOV, tables, deliveries, customers, expenses, estimated profit | Shipped |
| ADM-04 | Sales analytics with ranges and comparison | P1 | Daily/weekly/monthly/yearly/custom; previous period | Shipped |
| ADM-05 | Top/least items, payment and fulfilment breakdown | P1 | Derived from persisted orders | Shipped |
| ADM-06 | Orders list with filters and lifecycle actions | P0 | Status/fulfilment filters; actions enforce transitions | Shipped |
| ADM-07 | Restaurant/branch management | P1 | Create/edit details and pickup coordinates | Shipped |
| ADM-08 | Customers derived from orders | P1 | Name, phone, orders, lifetime spend | Shipped (no customer accounts) |
| ADM-09 | Payments/transactions list | P0 | Status, method, provider, amount; never secrets | Shipped |
| ADM-10 | Offers and discounts | P2 | Create/apply/expire offers | Shipped |
| ADM-11 | Pagination and saved filters | P2 | Large lists remain responsive | Not implemented |

### 5.6 Inventory, suppliers and purchasing

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| INV-01 | Grocery item master (unit, min stock, price, expiry, location, supplier) | P0 | Validation; soft deactivate | Shipped |
| INV-02 | Stock ledger for every movement | P0 | Signed quantity, type, cost, actor, time | Shipped |
| INV-03 | Reject movements below zero stock | P0 | 409 and no ledger entry | Shipped |
| INV-04 | Low-stock and expiry alerts | P1 | Alerts surface on the dashboard and inventory page | Shipped |
| INV-05 | Stock valuation | P1 | Sum of quantity × unit price | Shipped |
| INV-06 | Supplier profiles and balances | P0 | Outstanding balance tracks unpaid purchases | Shipped |
| INV-07 | Purchase invoice with line items | P0 | Receiving increases stock transactionally | Shipped |
| INV-08 | Supplier payments | P0 | Payment reduces the purchase and supplier balance | Shipped |
| INV-09 | Recipe/ingredient consumption from orders | P2 | Completed orders deduct ingredients when a recipe is configured | Not implemented |
| INV-10 | Stock transfers between branches | P2 | Transfer out/in ledger pairs | Not implemented |

### 5.7 Employees, attendance and payroll

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| HR-01 | Employee profile with code, role, department, branch, salary | P0 | Unique code; status lifecycle | Shipped |
| HR-02 | Daily attendance (present/absent/leave/half-day, in/out) | P0 | One record per employee/day; upsert | Shipped |
| HR-03 | Worked hours and overtime | P0 | Overtime = worked − standard shift when not supplied | Shipped |
| HR-04 | Monthly attendance summary | P1 | Counts, overtime and worked hours | Shipped |
| HR-05 | Leave requests and approvals | P2 | Request → approve/reject with audit | Not implemented |
| HR-06 | Monthly payroll generation | P0 | Idempotent per employee/month | Shipped |
| HR-07 | Configurable allowances, overtime pay and absence policy | P0 | Zero unless configured; never invented | Shipped |
| HR-08 | Salary advances and FIFO recovery | P1 | Fully recoverable advances deducted; recorded | Shipped |
| HR-09 | Mark payslip paid and history | P0 | Status and paid timestamp | Shipped |
| HR-10 | Payslip print/download | P1 | Printable slip per employee | Partial (CSV payroll report) |

### 5.8 Reports and audit

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| REP-01 | Sales CSV export by date range | P0 | File downloads with headers | Shipped |
| REP-02 | Inventory valuation CSV | P1 | One row per item | Shipped |
| REP-03 | Payroll CSV by month | P0 | One row per payslip | Shipped |
| REP-04 | Attendance CSV | P1 | One row per attendance record | Shipped |
| REP-05 | PDF/Excel report formats | P2 | Download as PDF/XLSX | Shipped |
| AUD-01 | Audit trail of admin mutations | P0 | Action, entity, actor, details, time | Shipped |
| AUD-02 | Audit log viewer with filters | P1 | Filter by entity type | Shipped |

### 5.9 Authentication and access control

| ID | Requirement | Priority | Acceptance criteria | Status |
|---|---|---|---|---|
| SEC-01 | Staff login with username/password | P0 | BCrypt verification; generic error on failure | Shipped |
| SEC-02 | Bearer token sessions | P0 | Hash stored; expiry; revocable logout | Shipped |
| SEC-03 | Role-based authorization | P0 | ADMIN/MANAGER/KITCHEN boundaries enforced server-side | Shipped |
| SEC-04 | First admin bootstrap from env | P0 | Created only if missing | Shipped |
| SEC-05 | Staff account management | P0 | Create, role change, disable, delete; last-admin protection | Shipped |
| SEC-06 | Customer accounts | P2 | Customer can log in and see history | Not implemented |
| SEC-07 | Password reset and MFA | P2 | Secure reset and second factor | Not implemented |
| SEC-08 | Rate limiting / lockout | P1 | Repeated failures are throttled | Not implemented |

## 6. Non-functional requirements

### Security and privacy

- Passwords hashed with BCrypt; bearer tokens stored as SHA-256 hashes.
- Admin endpoints and staff mutations require authentication and the right role.
- No payment secrets or provider signatures in API responses.
- CORS restricted in production; HTTPS required.
- Audit logs retained for sensitive operations.
- Customer PII limited to name and phone on orders.

### Performance and scale

- Menu and QR resolution: < 500 ms locally.
- Route preview: < 1 s for a city-scale network; graph is cached in memory.
- Admin lists should paginate once data grows.
- OSM import is a startup operation for city/state extracts.

### Reliability

- Orders, stock, purchases and payroll are transactional.
- Idempotency key prevents duplicate orders.
- Route snapshots are immutable per delivery.

### Usability and accessibility

- Mobile-first customer experience; responsive admin.
- Semantic HTML, labeled inputs, keyboard-usable controls.
- Clear loading, empty, success and error states.
- Currency INR; English UI (localization later).

### Compatibility

- Modern evergreen browsers; Node 20.9+ / Java 25 for development.

### Observability

- Structured logs from Spring; audit trail in the database.
- Health of routing imports visible in startup logs.

## 7. Data and integrations

- PostgreSQL is the system of record (relational tables only).
- OSM road data: XML extract imported into `road_nodes` / `road_edges`.
- Map tiles: OpenStreetMap raster for development; compliant tile provider or
  self-hosted tiles for production.
- Payments: provider abstraction with a demo mock; Razorpay scaffold exists.
- No external geocoder yet (documented integration path in `GEOCODING.md`).

## 8. UX principles

- Customer: warm, appetizing, fast, mobile-first.
- Admin: minimalist enterprise SaaS, neutral surfaces, dense but readable
  tables, one accent color for actions, no decorative gradients or fake charts.
- Every number shown to staff must come from the database or be clearly labeled
  as an estimate.
- Destructive actions require confirmation; irreversible financial actions show
  their effect before submitting.

## 9. Release plan

| Phase | Scope | Status |
|---|---|---|
| Phase 1 | QR dine-in ordering, menu, KDS, admin tables/menu | Shipped |
| Phase 2 | Payments (mock UPI/counter), delivery routing and pricing, delivery/pickup fulfilment | Shipped |
| Phase 3 | Admin ERP shell, analytics, inventory/purchasing, HR/payroll, reports, audit, staff RBAC | Shipped |
| Phase 4 | Table sessions and billing, realtime push, per-item KDS, offers | Next |
| Phase 5 | Customer accounts, geocoding, OSM PBF, PDF/Excel reports, provider integrations | Planned |

## 10. Open questions

1. Should menus and categories be scoped per restaurant/branch? (Currently global.)
2. Is a table session required before the bill can be settled, or is per-order billing enough?
3. Which payment provider is the production target, and who owns merchant credentials?
4. Should customers have accounts, or stay anonymous with phone-based history?
5. What is the payroll policy for absences (none by default today)?
6. Which tile provider will be used in production?
7. Is multi-branch stock transfer required in the first inventory release?

## 11. Out of scope (for now)

- Native mobile apps.
- Customer loyalty points and marketing automation.
- Full accounting/general ledger and tax filing.
- Multi-country tax engines.
- Courier partner integrations (Swiggy/Zomato/Uber Direct style).
- Real-time chat or notifications (SMS/WhatsApp/email).

## 12. Acceptance scenarios

The product is accepted when these workflows pass end to end:

**A - Dine-in:** admin creates a restaurant and table → QR is scanned → the right
table/menu opens → order is placed and stored → kitchen accepts, prepares and
completes → customer sees the status → payment is recorded → the table is free
after settlement.

**B - Delivery:** customer picks delivery → selects a location on the map →
backend returns a road route → distance, ETA and fee are calculated → checkout
creates the order and delivery → admin assigns a courier and advances its
status → customer sees progress.

**C - Admin:** admin signs in → reviews sales → checks orders → records stock
and a purchase → adds an employee, attendance and payroll → downloads reports →
sees audit entries.

**D - Kitchen:** a new order appears → accepted → preparation starts → items are
ready → order completes → status is visible to customer and admin.

## 13. Appendix - requirement status source

Statuses above reflect the repository at version 1.0 of this PRD. The
authoritative, timestamped change history is `UPDATES.md`; test evidence is in
`TEST_REPORT.md`; gaps and roadmap are in `SYSTEM_AUDIT.md`.
