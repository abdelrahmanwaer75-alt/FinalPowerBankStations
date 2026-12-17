## Running the API on Railway next to the database

The Render API sits in Oregon while the MySQL database is on Railway in EU West. Every database round trip then costs about 300 ms, which makes each API request take 1-1.5 s. Running the API in the same Railway project as the database removes that distance.

1. In the Railway project that hosts MySQL, add a service from this repository with Root Directory set to `backend`.
2. Set `DB_URL` to `jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}` so the app uses the private network instead of the public proxy. Copy the other variables from the Render service (`DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, the Mailjet keys) and set `PORT=8080`.
3. Generate a public domain for the service, then point the frontend's `VITE_API_BASE_URL` at it and redeploy.
4. Keep the Render service running as a fallback. Switching back is only an environment variable change plus a redeploy.
# Deploy with Vercel and Render

This setup deploys the Vite frontend to Vercel and the Spring Boot API to Render. Both can redeploy when changes are pushed to the connected GitHub branch. MySQL must be hosted separately; the API expects a MySQL JDBC URL and credentials.

## 1. Deploy the frontend on Vercel

1. Import this GitHub repository in Vercel.
2. Set **Root Directory** to `frontend` and keep the Vite build defaults (`npm run build`, output directory `dist`).
3. Add the environment variable `VITE_API_BASE_URL` with the Render API origin, for example `https://powerbank-api.onrender.com` (no trailing slash and no `/api`).
4. Deploy. The `frontend/vercel.json` rewrite supports React Router page refreshes.

If the frontend is deployed before the API exists, add `VITE_API_BASE_URL` after creating the API and redeploy the frontend.

## 2. Deploy the API on Render

1. In Render, create a **Blueprint** from this repository and use the root `render.yaml` file, or create a Web Service using Docker with `backend/Dockerfile` and `backend` as the Docker context.
2. Set the prompted environment values:
   - `DB_URL`: JDBC URL for the external MySQL service, such as `jdbc:mysql://HOST:PORT/DATABASE?sslMode=REQUIRED` (use the provider's required TLS options).
   - `DB_USER` and `DB_PASSWORD`: database credentials.
   - `JWT_SECRET`: a newly generated random secret of at least 32 characters.
   - `CORS_ALLOWED_ORIGINS`: the exact Vercel production origin, such as `https://your-project.vercel.app`, with no trailing slash. Add more origins comma-separated if needed.
   - `MAILJET_API_KEY`, `MAILJET_SECRET_KEY`, and `MAIL_FROM`: needed for signup and password-reset email codes.
3. Render supplies `PORT`; the Spring app already reads it.

Free Render web services sleep after 15 minutes without traffic. The first request after that can take about a minute to wake the API.

## 3. Prepare MySQL before connecting the API

Choose a MySQL provider that supports the project's MySQL triggers. Create a database and import its schema only into a new, empty database. **The checked-in `database/schema.sql` begins with `DROP DATABASE IF EXISTS`; do not run it against a database containing data.** Use the provider's documented connection URL and TLS settings.

## 4. Automatic deployment

Connect both Vercel and Render to the same GitHub repository and production branch (currently `main`). Each service will build and deploy on pushes to that branch. Vercel and Render variables are configured in their dashboards; never commit secrets to Git.
