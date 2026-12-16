# PowerBank Stations backend

## Local setup

1. Install Java 21, Maven, and MySQL 8 (or MariaDB with compatible syntax).
2. Create the database from `../database/schema.sql` for a fresh install, then run `../database/run-migrations.ps1` for existing databases. Schema creation is destructive and is only for a new/reset database.
3. Set `DB_PASSWORD`.
4. Run `./run-local.ps1` from PowerShell. By default, local OTPs are printed in the backend terminal and Mailjet is skipped. Use `./run-local.ps1 -UseEmailDelivery` to send through Mailjet instead; the script securely prompts for its private secret. If `JWT_SECRET` is not set, the script generates an ephemeral local signing key for this run.

One-time codes are printed only when the local `local` profile enables `MAIL_DEV_CONSOLE_FALLBACK`; the base configuration defaults this option to false. Registration verification and password recovery codes otherwise use the Mailjet REST API. SMS delivery is not implemented. Mailjet notes that freemail sender addresses such as Gmail may have reduced deliverability; use an authenticated custom domain for production reliability.

If registration says the email is already registered, use **Log in**. If that account is still waiting for verification, open its verification page and request a new code after the backend has been restarted with the Mailjet settings.

## Runtime configuration

| Variable | Purpose |
| --- | --- |
| `DB_URL` | JDBC URL for the application database |
| `DB_USER`, `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | Random secret of at least 32 bytes; set in the deployment secret manager |
| `MAILJET_API_KEY` | Mailjet public API key |
| `MAILJET_SECRET_KEY` | Mailjet private API secret; store as a secret outside local runs |
| `MAIL_FROM` | Validated Mailjet sender address |
| `MAIL_SENDER_NAME` | Display name shown on email messages |
| `CORS_ALLOWED_ORIGINS` | Comma-separated exact frontend origins |
| `UPLOAD_DIR` | Persistent directory for private return photos |
| `PORT` | Backend HTTP port |

Production deployments must supply `JWT_SECRET`, database settings, Mailjet API credentials, an exact CORS origin, and persistent storage for `UPLOAD_DIR`. The React frontend build requires `API_BASE_URL`; `frontend/render-build.sh` passes that origin to Vite as `VITE_API_BASE_URL`.

Authentication throttling is in-memory and applies per identifier and client address. A multi-instance production deployment should move these counters to a shared store. Bearer tokens are held in browser session storage, invalidated by logout or password changes, and have an eight-hour maximum lifetime.
