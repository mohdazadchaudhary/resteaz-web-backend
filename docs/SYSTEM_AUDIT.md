# RestEaz System Audit

Date: 2026-12-07
Scope: `restaurant-backend` (Spring Boot 4 / Java 25 / PostgreSQL 18) and
`resteaz-web` (Next.js 16 / React 19 / TypeScript / Tailwind 4).

This audit reflects the current source code, not older documentation. Some
statements in `RESTEAZ_QUICK_LEARNING_GUIDE.md` predate the payment, delivery,
routing and order-fulfilment work below.

## 1. Architecture

- Frontend: one large customer page (`app/page.tsx`) that also hosts the KDS via
  `#kds`, two admin pages (`/admin/tables`, `/admin/menu`), an order-tracking
  page and a QR landing redirect.
- API client: `lib/api.ts` (typed fetch wrapper).
- Backend: controller → service → repository → PostgreSQL. Entity schema is
  mostly managed by Hibernate `ddl-auto=update`, with Flyway for selected
  migrations (V1–V4).
- Delivery routing: custom Dijkstra engine over `road_nodes`/`road_edges`,
  OSM XML importer, distance/time preferences, delivery pricing.

## 2. Module status

| Area | Status | Notes |
|---|---|---|
| Restaurant CRUD | Partial | list/create/get + pickup-point; no update/deactivate UI |
| Table management | Partial | create/list/deactivate; no reactivation, capacity, sessions or occupancy |
| QR ordering | Working | UUID token, QR render/download, token → table → menu |
| Customer menu | Working | search, category/diet filters, images, availability |
| Cart | Partial | in-memory only, no persistence, no special instructions |
| Checkout | Working | dine-in, delivery and pickup orders; counter + mock UPI payment |
| Payment | Partial | provider abstraction + mock; no webhook/refund/settlement |
| KDS | Working | real orders, per-item preparation, priority, timers, WebSocket push + polling fallback |
| Order tracking | Working | customer status page, polling |
| Delivery + maps | Working | MapLibre map, OSM tiles, backend route geometry, pricing, XML/PBF import, admin delivery board |
| OSM routing | Working | XML import, bbox network API, Dijkstra |
| Admin dashboard | Missing | no shell, no analytics, no separate admin experience |
| Auth / RBAC | Working (staff) | Bearer-token login with ADMIN/MANAGER/KITCHEN roles; customer accounts, password reset and MFA still missing |
| Sales analytics / reports | Missing | no aggregation or export endpoints |
| Inventory / grocery | Missing | no entities, APIs or UI |
| Suppliers / purchases | Missing | no entities, APIs or UI |
| Employees / attendance / payroll | Missing | no entities, APIs or UI |
| Customers | Missing | only implicit through orders |
| Offers / discounts | Working | Offer codes with caps, limits, validity and fulfilment targeting; applied at checkout |
| Audit logs | Missing | none |
| Table sessions / billing | Working | Sessions group dine-in orders; bill request, full/partial settlement, table transfer and release implemented |
| Realtime push | Working | `/ws/orders` pushes staff order events and `/ws/deliveries` pushes customer delivery updates; polling remains a fallback |

## 3. Bugs, inconsistencies and broken integrations

1. **`lib/api.ts` parses JSON for every success** – DELETE returns an empty 200
   body, so a successful delete throws in the UI. Confirmed in the learning
   guide and still present.
2. **Global navigation clutter** – `app/layout.tsx` renders a dark global nav
   with Home/KDS/Admin Tables/Admin Menu above every page, including the
   customer app which already has its own header. Admin screens have no shell
   of their own.
3. **KDS is embedded in the customer page** – `/admin/orders` redirects to
   `/#kds`; there is no standalone kitchen screen.
4. **Categories, menu items and add-ons are global** – not restaurant-scoped,
   despite multi-restaurant data.
5. **Inactive tables cannot be reactivated in the UI.**
6. **No add-on delete endpoint.**
7. **Payment status and order status are separate lifecycles** – no table
   settlement/bill workflow.
8. **Delivery status is not shown in the order tracking page** – only the order
   status.
9. **No pagination** on order/menu/table listings.
10. **Order history depends on `RESTEAZ_QUICK_LEARNING_GUIDE.md`-era global
    navigation**; admin pages duplicate layout styles (blue buttons/headers)
    with no design system.

## 4. Database observations

- `orders.table_id` is nullable since V4 (delivery/pickup).
- `delivery_route_points` is an ordered element collection; deliveries snapshot
  route geometry.
- Flyway migrations cover only selected changes; most schema is Hibernate
  `ddl-auto=update`. This works locally but is not a production migration
  strategy.
- No indexes beyond primary keys, FK-generated indexes and the ones added for
  deliveries/road edges.
- `payments` has provider columns; no settlement/refund table.

## 5. Security findings

- ~~All endpoints are public; there is no login.~~ Staff authentication and
  role-based access control are now implemented for admin APIs and staff
  mutations (ADMIN/MANAGER/KITCHEN). Customer-facing endpoints intentionally
  remain public.
- CSRF is disabled because the API is stateless and uses bearer tokens; CORS
  still allows all origins and should be restricted in production.
- Payment provider secrets are read from environment variables (good).
- Still open: no rate limiting, no password reset/MFA, tokens are tab-scoped in
  sessionStorage, and the default development admin password must be changed.
- Audit logging now covers sensitive admin mutations and login events.

## 6. Performance findings

- KDS polls every 8 s per open client; customer tracking every 5 s.
- Large order lists are unpaginated.
- Routing graph is cached in memory (good); OSM import is startup-only and
  single-threaded JPA inserts.
- Menu images are served from local disk.
- Next.js page is a single very large client component.

## 7. UI/UX findings

- Customer experience is styled and coherent (amber/stone theme).
- Admin pages use a different, default-looking style (blue/gray) and no shared
  shell.
- No loading/empty/error consistency across admin pages.
- No charts or business overview.
- Delivery map is available in the customer checkout only.

## 8. Implementation roadmap

Status updated 2026-12-07 after the overhaul.

### P0 – Foundations and admin shell
- [x] Remove the global header clutter; create a dedicated admin shell with
      collapsible sidebar, responsive layout and consistent design system.
- [x] Fix the empty-response API client bug.
- [x] Add admin overview with real database-driven KPIs.

### P1 – Business analytics and admin ERP
- [x] Analytics backend (overview, sales series, top/least items, payment and
      fulfilment breakdowns; category revenue is aggregated through item
      categories in the sales data).
- [x] Sales & revenue page with charts and date filters.
- [x] Orders, customers, payments admin views.
- [x] Reports (CSV, PDF, Excel).

### P2 – Inventory, suppliers and purchases
- [x] Grocery items, stock transactions, low-stock and expiry alerts.
- [x] Suppliers, purchases and supplier balances.
- [x] Admin inventory and purchasing UI.

### P3 – Employees, attendance and payroll
- [x] Employee profiles.
- [x] Daily attendance with check-in/out and overtime.
- [x] Monthly payroll with allowances, deductions, advances and payslips.
- [x] Admin UI for all three.

### P4 – Delivery and kitchen operations
- [x] Admin delivery board with MapLibre route view and status controls.
- [x] Standalone kitchen display with timer and overdue indicators.
- [x] Optional WebSocket push updates (staff order events; customer tracking and delivery views still poll).

### P5 – Security, sessions and realtime
- [x] Staff authentication and role-based access control (ADMIN/MANAGER/KITCHEN).
      Customer accounts, password reset and MFA remain open.
- [x] Table sessions, occupancy and bill settlement (settlement records payments
      and frees the table; split bills and transfers remain open).
- [x] WebSocket order updates (staff KDS and customer delivery tracking).
- [x] Audit logging on sensitive admin mutations.

### P6 – QA and demonstration
- [x] Backend unit + PostgreSQL integration tests.
- [x] Frontend unit tests, typecheck and production build.
- [x] Browser end-to-end workflows (driven with browser automation; not yet a
      committed CI suite).
- [x] Demo recordings captured from the running app as MKV. MP4 conversion is
      blocked by the missing ffmpeg; the conversion command is documented in
      `demo-videos/README.md`.

## 9. Honest limitations of this audit

- No production deployment configuration exists, so production readiness is not
  claimed.
- Percentages are deliberately omitted: they would imply precision the audit
  does not have.
- Some UI-only modes in older documentation have since become real (delivery,
  pickup, payment mock); the learning guide should be treated as historical.
