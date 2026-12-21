# PowerBank Stations

A rental network for power banks: customers find a station on the map, reserve a unit, rent it by the hour, and return it to any station in the network. Staff run the same network from an admin console with live stock, returns review, a customer wallet, and reports.

**Live site:** <https://www.powerpanks.store>

![Customer home](docs/screenshots/home.jpg)

## Features

**Customer side**

- Live map of 498 stations across Cairo, Giza and Alexandria, with available units and free docking slots per station
- Reserve a unit at a station, then start the rental and buy hours up front from the wallet
- Return to any active station, with the unused hours refunded to the wallet minus a configurable early-return share
- Photo inspection on return, with the result shown on a status page
- Wallet: top-up requests with a transfer photo, ledger history, gift balance earned from points
- Rental history, receipts, in-app notifications, profile and password changes, QR scanning, and a crack-detection demo

**Admin side**

- Dashboard built from live station and return data, with the stations closest to running out ranked on the server
- Stations: create, edit, delete single or bulk, with a refusal that names what still uses the station
- Units, QR labels, maintenance requests and device status history
- Returns queue: approve, reject or send for manual review, with the inspection photos inline
- Customers: search, per-customer wallet ledger, add or take balance with a written reason, undo any ledger line
- Top-up approvals, audit log, reports, and network settings

![Admin dashboard](docs/screenshots/admin-dashboard.jpg)

## Tech stack

| Layer | What it uses |
| --- | --- |
| Backend | Java 21, Spring Boot 3.3 (Web, Data JPA, Security, Validation), JWT via jjwt, Maven |
| Database | MySQL 8, schema and migrations in `database/` |
| Frontend | React 19, Vite 6, React Router 7, Leaflet 1.9, plain CSS |
| Routing service | Python 3 standard library only: uniform-cost search and A* over shipped street graphs |
| Data structures | The course's own structures in `backend/src/main/java/datastructure`: BST, heap, hash table, linked lists, queues, stacks, sorting, plus a console and a GUI |

## Architecture

```
React SPA (customer + admin)
        │  REST /api/**
        ▼
Spring Boot API ── JPA ── MySQL
        │
        ├── WalletService      every balance change, one locked row and one ledger line per move
        ├── RentalService      reservation → rental → return → settlement
        ├── ReturnReviewService staff decision on a returned unit
        └── datastructure/     the course structures, used by the services above
        │
        ▼
Python routing service (UCS and A* over street graphs)
```

The API is stateless: a JWT carries the user and the space (`CUSTOMER` or `STAFF`). Money moves only through `WalletService`, which locks the account row and writes the matching ledger entry in the same transaction. Prices, fees and limits are admin settings in the database, never constants in code.

## Repository layout

```
backend/            Spring Boot API
  src/main/java/com/powerbank/   controllers, services, repositories, entities, security
  src/main/java/datastructure/   the course data structures, their console and GUI
  src/test/java/                 44 JUnit tests
  src/main/resources/application.yml
frontend/           React + Vite single-page app
  src/customer/     customer pages and styles
  src/admin/        admin console pages and styles
  src/shared/       api client, i18n (English + Arabic), routing helpers
database/           schema.sql, migrations, sample data
routing-service/    Python routing service
deploy/             Caddy and docker compose for a self-hosted box
docs/screenshots/   the images in this README
```

## API surface

126 endpoints across 21 REST controllers. The main groups:

| Prefix | Purpose |
| --- | --- |
| `/api/auth` | register, verify, log in, refresh, password reset |
| `/api/stations`, `/api/powerbanks` | the network, availability, QR lookups |
| `/api/reservations`, `/api/rentals` | reserve, start, return, history, receipts |
| `/api/returns` | return filing, inspection photos, status |
| `/api/wallet` | balance, ledger, top-up requests |
| `/api/admin/**` | stations, units, returns, customers, wallet, users, audit, reports, settings |

## Database

30 tables: 26 in `database/schema.sql` plus the four wallet tables the API creates at start-up (`wallet_accounts`, `wallet_entries`, `wallet_topups`, `wallet_settings`).

The core tables are `users`, `stations`, `powerbanks`, `reservations`, `rentals`, `returns`, `inspection_images`, `manual_reviews`, `waiting_list`, `wallet_accounts`, `wallet_entries`, `wallet_topups`, `audit_logs` and `system_settings`. Five dated migrations in `database/migrations/` cover the changes made after the first schema.

## Running it locally

**Prerequisites:** Java 21, Maven 3.9+, Node 20+, MySQL 8.

**1. Database**

```bash
mysql -u root -p -e "CREATE DATABASE powerbank CHARACTER SET utf8mb4;"
mysql -u root -p powerbank < database/schema.sql
mysql -u root -p powerbank < database/sample_data.sql   # optional demo data
```

**2. Backend**

```bash
cd backend
export DB_URL="jdbc:mysql://localhost:3306/powerbank?useSSL=false&serverTimezone=UTC"
export DB_USER=root
export DB_PASSWORD=your-password
export JWT_SECRET="a-secret-of-at-least-32-characters-long"
mvn spring-boot:run          # http://localhost:8080
```

**3. Frontend**

```bash
cd frontend
npm install
npm run dev                  # http://localhost:3000
```

**4. Routing service (optional, for route planning)**

```bash
cd routing-service
PORT=8090 GRAPH_DIR=./graphs python3 app.py
```

**Tests**

```bash
cd backend && mvn test       # 44 JUnit tests
```

## Environment variables

**Backend**

| Variable | Required | Purpose |
| --- | --- | --- |
| `DB_URL` | yes | JDBC URL of the MySQL database |
| `DB_USER` | yes | database user |
| `DB_PASSWORD` | yes | database password |
| `JWT_SECRET` | yes | signing secret, at least 32 characters |
| `PORT` | no | HTTP port, defaults to 8080 |
| `CORS_ALLOWED_ORIGINS` | no | comma-separated allowed origins, defaults to localhost:3000 and :3001 |
| `UPLOAD_DIR` | no | where uploaded photos are written, defaults to `./uploads` |
| `MAIL_ENABLED` | no | turns email sending on or off, defaults to true |
| `MAILJET_API_KEY`, `MAILJET_SECRET_KEY` | no | Mailjet credentials for verification codes and notices |
| `MAIL_FROM`, `MAIL_SENDER_NAME` | no | sender address and name |
| `MAIL_DEV_CONSOLE_FALLBACK` | no | prints one-time codes to the console instead of sending them, local only |

**Frontend**

| Variable | Required | Purpose |
| --- | --- | --- |
| `VITE_API_BASE_URL` | yes in production | base URL of the API, defaults to `http://localhost:8080` |

**Routing service:** `PORT` (default 8080), `GRAPH_DIR` (default `./graphs`).

## Deployment

- Backend: Docker image built from `backend/Dockerfile`, deployed on Railway with the variables above
- Frontend: static build from `frontend/` (`npm run build`), deployed on Vercel, proxied at `www.powerpanks.store`
- Database: managed MySQL
- `render.yaml` and `deploy/` are kept for the Render and self-hosted Caddy paths

![Station map](docs/screenshots/map.jpg)

## Notes

- The interface is bilingual, English and Arabic, with full right-to-left layout in Arabic.
- One customer can hold one reservation at a time: a new reservation releases the one before it and refunds its fee.
- Every balance change writes a ledger line with who did it and why, and an admin can undo a line by writing its opposite; nothing is deleted from the ledger.
