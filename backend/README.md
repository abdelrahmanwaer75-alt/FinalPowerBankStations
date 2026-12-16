# PowerBank Stations backend

## Local setup

1. Install Java 21, Maven, and MySQL 8 (or MariaDB with compatible syntax).
2. Create the database from `../database/schema.sql` for a fresh install, then run `../database/run-migrations.ps1` for existing databases. Schema creation is destructive and is only for a new/reset database.
3. Set `DB_PASSWORD`. For email delivery, create a Brevo transactional API key and verify a sender address in Brevo. The local launcher securely prompts for the key and sender when they are not already set in the environment. The key is not written to a project file.
4. Run `./run-local.ps1` from PowerShell. If `JWT_SECRET` is not set, the script generates an ephemeral local signing key for this run.

The application never prints one-time codes. When email settings are missing, code delivery fails with a configuration error rather than exposing the code in server output. SMS delivery is not implemented.

If registration says the email is already registered, use **Log in**. If that account is still waiting for verification, open its verification page and request a new code after the backend has been restarted with the Brevo settings.

## Runtime configuration

| Variable | Purpose |
| --- | --- |
| `DB_URL` | JDBC URL for the application database |
| `DB_USER`, `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | Random secret of at least 32 bytes; set in the deployment secret manager |
| `BREVO_API_KEY` | Brevo transactional email API key |
| `MAIL_FROM`, `MAIL_SENDER_NAME` | Verified sender address and display name |
| `CORS_ALLOWED_ORIGINS` | Comma-separated exact frontend origins |
| `UPLOAD_DIR` | Persistent directory for private return photos |
| `PORT` | Backend HTTP port |

Production deployments must supply `JWT_SECRET`, database settings, Brevo credentials, an exact CORS origin, and persistent storage for `UPLOAD_DIR`. The React frontend build requires `API_BASE_URL`; `frontend/render-build.sh` passes that origin to Vite as `VITE_API_BASE_URL`.

Authentication throttling is in-memory and applies per identifier and client address. A multi-instance production deployment should move these counters to a shared store. Bearer tokens are held in browser session storage, invalidated by logout or password changes, and have an eight-hour maximum lifetime.
