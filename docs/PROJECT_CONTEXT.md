# RestEaz Project Context (handoff)

Updated: 2026-12-07 19:04 (+05:30)

This file preserves the working context so the next session can continue without
re-discovering the project. Read it together with `SYSTEM_AUDIT.md`,
`IMPLEMENTATION_REPORT.md` and `TEST_REPORT.md`.

## 1. Repositories and environment

| Location | Purpose | Remote |
|---|---|---|
| `D:\restaz\restaurant-backend` | Spring Boot 4 / Java 25 backend | `https://github.com/mohdazadchaudhary/resteaz-web-backend.git` |
| `D:\restaz\resteaz-web` | Next.js 16 / React 19 frontend | `https://github.com/mohdazadchaudhary/resteaz-web-Fontend-.git` |
| `D:\restaz` (workspace root) | Shared docs, demo recordings (not a git repo) | none |

Both repos are on `main` and were in sync with `origin/main` at handoff. The
latest feature commits are `7aa1a56` (backend) and `5badef8` (frontend);
documentation commits are added on top of those.

Local database: PostgreSQL `restaurant_db` (localhost:5432). Backend
configuration is in `restaurant-backend/src/main/resources/application.properties`;
the frontend reads `NEXT_PUBLIC_API_URL` / `NEXT_PUBLIC_APP_URL` from
`resteaz-web/.env.local`.

## 2. What works today (verified end-to-end)

- QR table ordering: `/table/{qrToken}` → `/?qrToken=...` → table + menu.
- Customer menu, filters, cart, add-ons, images.
- Checkout with three fulfilments: DINE_IN (QR/table), DELIVERY (address +
  map-selected coordinates + server-priced fee), PICKUP.
- Counter payment and mock UPI payment with retry.
- Order tracking page, Kitchen Display (the original `#kds` view).
- OSM routing: XML import, Dijkstra, SHORTEST_DISTANCE / FASTEST_TIME,
  viewport road-network API, route geometry/legs.
- Delivery management: dispatch records, status lifecycle, pricing, MapLibre
  map in the customer delivery tab and the admin delivery board.
- Dine-in table sessions and bill settlement: one session per table groups its
  orders, customers can request the bill, and staff settle it (recording the
  payment) to free the table.
- Realtime staff order events over WebSocket: the kitchen board refreshes
  instantly; polling remains a fallback.
- Admin console `/admin`: Overview, Sales, Orders, Restaurants, Kitchen,
  Inventory, Suppliers/Purchases, Employees, Attendance, Payroll, Delivery,
  Customers, Payments, Reports (CSV), Settings, Audit. Existing Tables & QR and
  Menu pages now run inside the admin shell.
- Staff authentication and RBAC: bearer-token login at `/admin/login`, roles
  `ADMIN` / `MANAGER` / `KITCHEN`, protected admin APIs and staff mutations.
  Accounts can be created, re-roled, disabled and deleted (ADMIN only, with
  last-admin and self-deletion protection).
- Audit log for admin mutations.

## 3. How to run

```powershell
# PostgreSQL must be running and restaurant_db must exist
cd D:\restaz\restaurant-backend
.\mvnw.cmd spring-boot:run

# second terminal
cd D:\restaz\resteaz-web
npm run dev
```

- Customer app: http://localhost:3000
- Admin console: http://localhost:3000/admin (sign-in at `/admin/login`)
- Backend: http://localhost:8080

Development bootstrap credentials are `admin` / `admin123`; set
`ADMIN_USERNAME` and `ADMIN_PASSWORD` before deploying. Staff accounts are
managed in Admin → Settings → Staff users & roles.

Java 25 comes from `JAVA_HOME` (`C:\Users\Mohd\.jdk\jdk-25.0.5.1+2`); the `java`
on PATH is 24, so run the packaged jar with `$env:JAVA_HOME\bin\java.exe`.

## 4. Tests

| Check | Command | Last result |
|---|---|---|
| Backend | `cd restaurant-backend; .\mvnw.cmd test` | 103 tests, 0 failures |
| Frontend unit | `cd resteaz-web; npm test` | 10 tests pass |
| Typecheck | `npx tsc --noEmit` | pass |
| Build | `npm run build` | pass, 24 routes |
| Lint | `npm run lint` | 0 errors, advisory warnings only |

## 5. Known gaps / next tasks (priority order)

1. **Per-item KDS preparation** and priority rules.
2. **Offers & discounts** - sidebar entry is marked "Soon"; no backend module.
3. **OSM PBF import** (currently `.osm` XML only) and **address geocoding**
   (see `resteaz-web/GEOCODING.md`).
4. **PDF/Excel reports** - CSV exports exist.
5. Pagination/saved filters for large admin lists.
6. Bill splitting and table transfer within a session.
7. Demo videos in MP4 (ffmpeg not installed; MKV recordings exist).
8. Customer accounts, password reset and MFA (staff auth is implemented).
9. Customer delivery tracking push (staff KDS is realtime; tracking polls).

## 6. Tomorrow's test plan

1. Start PostgreSQL, backend and frontend (section 3). Open `/admin`; it should
   redirect to `/admin/login`. Sign in with `admin` / `admin123`.
2. Open `/admin` and check each module: overview KPIs, sales range, orders,
   inventory (create item + stock movement), suppliers (create supplier +
   purchase + payment), employees, attendance, payroll (generate + mark paid),
   delivery board, reports CSV, audit logs, staff users in Settings.
3. Billing: place a dine-in order, request the bill from the table banner, then
   settle it in **Admin → Billing & Sessions** and confirm the table is freed.
3. Open `/` and test: QR table selection, dine-in order, delivery mode
   (select destination on the map, address, fee breakdown, place order),
   pickup order, UPI mock success/failure/retry, order tracking, KDS status
   updates (signed in).
4. Regression check: existing menu/category/add-on admin and image upload.
5. RBAC check: create a KITCHEN user in Settings, sign out and sign in as it;
   only the Kitchen Display should be visible and `/admin/payroll` should
   return 403.
6. For a Mumbai run: set `OSM_IMPORT_FILE` to a Mumbai `.osm` extract,
   `OSM_IMPORT_REPLACE=true`, `DELIVERY_ORIGIN_LATITUDE/LONGITUDE` to the
   restaurant, and restart the backend.

Known caveats while testing:

- Development admin credentials are `admin` / `admin123`; production must set
  `ADMIN_PASSWORD`.
- Tokens are tab-scoped in `sessionStorage`; there is no password reset or MFA.
- MapLibre's worker is served from `resteaz-web/public/maplibre/`; keep it in
  sync after upgrading `maplibre-gl`.
- OSM raster tiles are for development; use a compliant tile provider later.
- The delivery address is typed by the user; there is no geocoding.
- Demo data from the verification run exists in the dev DB: orders #41-43 and
  #62, deliveries #6/#10, table session #1 (settled), "Basmati Rice",
  `EMP-001`, one attendance and one payroll, and the `kitchen.demo` staff
  account.

## 7. Shared artifacts

- `SYSTEM_AUDIT.md` - audit + roadmap status.
- `IMPLEMENTATION_REPORT.md` - features, repairs, API/DB changes, file list,
  startup instructions, limitations.
- `TEST_REPORT.md` - automated and browser E2E evidence.
- `UPDATES.md` - timestamped change log.
- `demo-videos/` - two real MKV recordings (~94 s admin, ~139 s customer) and
  conversion instructions. They are intentionally not committed to git (binary
  size and MKV format); convert to MP4 when ffmpeg is available.

## 8. Session decisions worth knowing

- Delivery/pickup were implemented as real order fulfilments rather than UI
  stubs; `Order.table` is nullable and Flyway `V4` handles existing databases.
- Payroll money rules default to zero - no deduction is ever invented.
- Revenue is defined as non-cancelled orders that are paid or completed;
  expenses are received purchases plus paid payroll. Net profit is an estimate.
- The React Compiler rule `react-hooks/set-state-in-effect` is kept as a warning
  (documented in `eslint.config.mjs`) because client-side data loading
  intentionally flips loading state in effects.
- Staff auth uses Spring Security with opaque bearer tokens rather than
  Firebase/Supabase: no external project credentials are required, and RBAC
  must be enforced by Spring anyway. A managed identity provider can replace the
  login endpoint later without changing the authorization model.
- Bill settlement records a `TABLE_SETTLEMENT` payment for every unpaid order in
  the session and marks the session settled; it is blocked while a UPI payment
  is pending.
- Realtime uses a raw authenticated WebSocket (`/ws/orders`) with the bearer
  token in the handshake query parameter (browsers cannot set handshake
  headers) and small event payloads; clients refetch authoritative order data.
