# PowerBank Stations — performance and responsive audit

Audit date: 2026-12-17. Scope: the React/Vite customer and staff interfaces, Spring Boot API, JPA/MySQL access paths, and deployment configuration. The changes are on local branch `codex/complete-audit-responsive`; they have not been deployed.

## Architecture

- Frontend: React 19 and Vite 6, client-rendered SPA with lazy page and map imports. Vercel serves the static frontend. No server rendering or shared query-cache library.
- Backend: Spring Boot 3.3.5 / Java 21 REST API, stateless JWT security, Spring Data JPA and some JDBC, deployed as a Render web service.
- Database: MySQL on Railway, reachable through a TCP proxy from Render according to the deployment setup. The exact regions and live database query plans were not available in this audit.
- Monitoring: no APM/traces, production DB query timing, or real-user web-vitals data was available. The database and production host could not be inspected from this workspace.

## Highest-impact findings

1. **Production API latency is the strongest measured user-facing bottleneck.** Before code changes, five public GET requests had medians of 1,811 ms for `/api/stations` (3,639-byte body) and 776 ms for `/api/pricing/active` (163-byte body). These are end-to-end times from this machine; they include Render, network, and database time and do not identify which part is slow.
2. **Two concrete N+1 patterns were fixed without changing API responses.** Admin inventory now fetches stations with one left join. The customer's waitlist view now loads the relevant queues in one query, calculates positions per station in memory, and fetches station relations with an entity graph. A test checks that queue query count stays fixed and positions remain scoped to their station.
3. **Mobile navigation and form zoom were fixed.** The staff navigation is now a compact accessible menu on widths at or below 960px instead of a horizontally scrolling row. Narrow-screen form controls use 16px text to prevent iOS Safari's focus zoom. Other customer/admin styles were reviewed for responsive breakpoints; a visual device check was unavailable.

## Measurements

| Measurement | Before | After local changes | Notes |
| --- | ---: | ---: | --- |
| Initial JS gzip | 93,710 B | 93,721 B | 3 production builds each; +11 B, no meaningful difference |
| Initial CSS gzip | 5,739 B | 5,776 B | 3 production builds each; +37 B (0.64%), from menu and mobile-input rules |
| All JS gzip | 186,119 B | 186,215 B | Includes lazy route/map chunks; +96 B |
| All CSS gzip | 24,933 B | 25,104 B | +171 B |
| Frontend test suite | 7 passed | 8 passed | Added one responsive-navigation structural test; 3-run benchmark reruns the suite |
| Backend tests | None existed | 1 passed | Added a waitlist batching/position regression test |
| API `/api/stations` | 1,811 ms median; 1,734–2,393 ms range | Not measured | A repeat request from this environment failed at network access, so no post-change production reading is claimed |
| API `/api/pricing/active` | 776 ms median; 736–919 ms range | Not measured | Same limitation |

Bundle figures use the repository's unchanged `performance-benchmark.ps1`, three Vite production builds, Node v24.19.0 and npm 11.17.0 on this Windows workspace. They are compressed local asset sizes, not browser transfer or Core Web Vitals. API timings are five public GET samples before the local changes; no API response hashes were retained, and a post-change fingerprint comparison could not be made. The API source changes have not been deployed, so production before/after comparisons require deployment and another measurement.

## 31-point scorecard

Verdicts: Pass, Fixed, Recommend, Needs decision, or N/A. Impact estimates refer to potential effect on this app.

| # | Item | Verdict | Evidence | Impact |
|---:| --- | --- | --- |:---:|
| 1 | Skeletons / loading placeholders | Recommend | `App.jsx` and admin pages have loading states, often text or blank-state placeholders; no consistent sized skeleton system. | M |
| 2 | Optimistic updates | Pass | Reservation and destructive flows wait for server confirmation; keeping this behavior avoids displaying uncommitted financial/availability state. | L |
| 3 | Stream AI responses | N/A | No AI response path found in the app. | — |
| 4 | Responsive modern image formats | Pass | Home hero has WebP `srcSet` variants and PNG fallback in `HomePage.jsx`. | M |
| 5 | Lazy-load below-fold images | Pass | Return photo previews use `loading="lazy"`; map and page code split. | L |
| 6 | Remove unused/heavy dependencies | Recommend | Vite manifest is compact, but no dependency-usage analyzer was installed or run. | L |
| 7 | Split JavaScript by route/heavy component | Pass | `App.jsx` uses `React.lazy`; maps are lazy imports; initial JS gzip is 93,715 B. | M |
| 8 | Defer third-party scripts | Pass | No analytics/chat script tags found in `frontend/index.html`. | L |
| 9 | Font loading | Recommend | Google Fonts stylesheet is external and preconnected in `frontend/index.html`; no local WOFF2 or `font-display` control. | L |
| 10 | SSR/static rendering of shared pages | N/A | This is a client-rendered SPA; conversion would be a larger architectural decision. | — |
| 11 | Avoid unnecessary React renders | Recommend | No React Profiler/browser trace was available; no speculative memoization applied. | M |
| 12 | Virtualize large tables/lists | Recommend | Admin inventory is returned as a full list; mobile card layout exists, but virtualization would require evidence and likely API/UI review. | M |
| 13 | Debounce/cancel search | Recommend | No full search/request trace was available; inspect individual screen searches before changing debounce semantics. | L |
| 14 | Deduplicate/cache API reads | Recommend | No shared frontend query cache. Avoid caching availability, account, or auth reads without explicit freshness/invalidation rules. | M |
| 15 | Paginate API result sets | Needs decision | Some admin/list endpoints can return unbounded rows; pagination changes API contracts and needs approval plus client updates. | H |
| 16 | Parallelize independent requests | Fixed | Independent customer station/detail reads were parallelized in the previous performance change; dependent return/rental requests remain sequential. | M |
| 17 | Timeout external calls | Recommend | `frontend/src/shared/services/api.js` accepts abort signals but sets no default timeout; adding one needs product-specific timeout/retry choices. | M |
| 18 | Compression | Recommend | Vercel/Render are managed hosts, but response `Content-Encoding` could not be verified because repeat network access failed. | M |
| 19 | CDN for static assets | Pass | Static frontend is deployed on Vercel, which serves the site through its platform edge. | M |
| 20 | Browser cache headers | Recommend | Hashed Vite assets are generated, but `frontend/vercel.json` only defines SPA rewrites; explicit cache headers were not verified. | L |
| 21 | Background jobs for slow tasks | Recommend | Email flows exist, but measured mail-send duration and async delivery requirements were unavailable; do not change delivery semantics blindly. | M |
| 22 | Fix ORM N+1 queries | Fixed | `AdminInventoryService` now calls `findAllWithStation()` (one left fetch join). `WaitingListService.mine()` batches relevant queues and station loading; test asserts one queue query and station-local positions. | H |
| 23 | Database indexes | Recommend | Schema has `(station_id,status)` and `(user_id,station_id)` indexes for waiting-list paths. No live `EXPLAIN` or row distribution, so no index migration was added. | M |
| 24 | Select only used columns | Recommend | Inventory still materializes power-bank entities; station relation query count is fixed, but a projection should be compared with plans and representative results first. | L |
| 25 | Connection pooling | Pass | Spring Boot uses Hikari defaults via the datasource; `application.yml` sets a 15-second connection timeout. Live pool saturation was unavailable. | M |
| 26 | Cache stable/high-read data | Recommend | No Redis or application cache added. Existing inventory/availability freshness makes cache invalidation consequential. | M |
| 27 | Place app near database | Needs decision | Render and Railway regions could not be verified from this environment; their locations affect every DB-backed request. | H |
| 28 | Load balance app instances | N/A | One small Render service; no traffic/CPU evidence justifies extra instances or spend. | — |
| 29 | Distributed request tracing | Recommend | No OpenTelemetry/APM traces; endpoint time cannot be separated into app, DB, and upstream spans. | H |
| 30 | Real-user performance monitoring | Recommend | No web-vitals/RUM telemetry found. Adding a vendor/instrumentation requires a privacy and cost decision. | M |
| 31 | Slow-device/network test | Needs decision | Lighthouse/Chrome tooling and local browser access were unavailable; no mobile viewport screenshot or throttled run could be captured. | H |

## Implemented changes

- `backend/src/main/java/com/powerbank/repository/PowerBankRepository.java`: added a left-fetch-join inventory read method.
- `backend/src/main/java/com/powerbank/admin/AdminInventoryService.java`: uses the joined method, keeping the existing response DTO and ordering behavior.
- `backend/src/main/java/com/powerbank/repository/WaitingListRepository.java` and `WaitingListService.java`: added station relation loading and one batch query for queue ranks; ranks remain ordered per station and response shape is unchanged.
- `backend/src/test/java/com/powerbank/service/WaitingListServiceTest.java`: regression test covers stable query count and per-station positions.
- `frontend/src/admin/pages/AdminManagementPages.jsx` and `frontend/src/admin/styles/admin-shell.css`: added an accessible mobile staff-menu toggle with a two-column menu at tablet/mobile sizes.
- `frontend/src/shared/styles/app.css`: sets form-control text to 16px at narrow widths to prevent iOS Safari input-focus zoom.

## Remaining work, ranked

1. Compare Render and Railway regions, then instrument API requests and DB spans to locate the measured 0.7–1.8 s endpoint latency. Check cold and warm requests separately.
2. Run `EXPLAIN ANALYZE` on the live schema using representative data. Evaluate pagination for inventory and other unbounded admin lists; this requires API contract changes and approval.
3. Capture Lighthouse mobile results and screenshots on common customer/admin routes at narrow phone, tablet, and desktop widths. This workspace had no local browser access, so CSS review is not a visual QA substitute.
4. Verify gzip/Brotli and Vercel static cache headers from production, then add explicit headers only if response inspection shows they are missing.
5. Add tracing/real-user metrics only after selecting acceptable privacy, retention, and cost settings.

## What I could not measure or got wrong

- No Railway DB credentials were configured in this environment and local MySQL was not listening. No live query plans, row counts, lock data, or Hikari pool metrics were available.
- No local Chrome, Lighthouse CLI, or browser access was available. Responsive changes passed the Vite build and static code review, but visual behavior on real devices is unverified.
- A second set of public API requests failed before receiving HTTP responses, so the API baseline has no post-change comparison. The earlier measurements cannot tell whether Render cold starts, database region/latency, SQL work, or network distance caused the delay.
- No response-body fingerprints were saved from the baseline, therefore behavior equivalence is checked through unchanged DTOs and the added unit test rather than a before/after live API hash.
- Bundle-size changes are small and slightly positive in size; they are not a speedup claim. The backend query changes are expected to remove repeated DB round trips, but production latency impact remains unmeasured until deployed.

## Follow-up fixes — 2026-12-17

- Staff removal now writes a valid JSON object to `audit_logs.details`, whose MySQL column is JSON. The previous plain-text value could be rejected by MySQL and surfaced as the generic reservation/status conflict message. This was inferred from the schema and removal code; live database logs were not available to independently inspect the rejected statement.
- Admin pages now use consistent line height, text wrapping, and flexible title widths to prevent headings and long values from colliding across the staff console. Customer profile headings also wrap, and return-station details can break long strings.
- Revalidated after these fixes: frontend tests 8/8 and Vite production build passed; backend tests 1/1 passed.
