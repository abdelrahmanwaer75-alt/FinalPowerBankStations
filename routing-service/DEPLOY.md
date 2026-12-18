# Deploying the routing service

Railway builds this directory on its own, next to the Java API; the two do not
share memory, so this service's graphs do not compete with the API.

1. Railway project `alluring-caring` -> New -> GitHub repo ->
   `abdelrahmanwaer75-alt/FinalPowerBankStations`.
2. Settings -> Source -> Root Directory: `routing-service`.
   Railway finds the Dockerfile and uses it; no build command or start command
   is needed.
3. Deploy. First start reads the three graphs, about 4 seconds, and the log
   prints one line per area with its node and edge count.
4. Settings -> Networking -> Generate Domain. Note the URL, for example
   `https://powerbank-routing-production.up.railway.app`.
5. Check it: `curl <url>/health` returns the three areas and their sizes.
6. Point the site at it: Vercel -> the site project -> Settings ->
   Environment Variables -> `VITE_ROUTING_API_URL` = the Railway URL, then
   redeploy. The site calls `<url>/route`; if the variable is missing or the
   service is unreachable the page falls back to the browser copy of the same
   search, so the page never breaks.

Measured on this machine with all three graphs loaded: 47-58 MB resident,
94 MB peak during start-up, and 0.1-0.7 CPU-seconds per route request.
