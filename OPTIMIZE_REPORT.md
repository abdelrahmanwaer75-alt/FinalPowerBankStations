# PowerBank Stations performance audit

Audit scope: the customer and admin React/Vite frontend, Spring Boot API sources, MySQL access paths, deployment configuration, and repository artifacts. Production infrastructure and the Railway database were not directly accessible for server-side profiling.

## Findings and changes

| Area | Finding | Action / limit |
| --- | --- | --- |
| Frontend startup | Customer and admin pages and map code were included in large initial bundles. | Lazy route and map loading; initial JavaScript gzip fell from 156,807 B to 93,686 B (−40.25%), and initial CSS from 16,320 B to 5,739 B (−64.8%). |
| Home image | Original PNG was 1,721,102 B. | Added 480/960/1536 px WebP images; sizes 18,396/48,598/92,528 B, with PNG fallback. |
| Customer station details | Independent waitlist and station detail requests were sequential. | Run independent requests concurrently. |
| Return review API | Return image metadata was loaded per row, causing redundant queries. | Batch-load images and fetch required rental/return relations with an EntityGraph. No endpoint DTO contract change. |
| Hosting cold start | Public Render API sampling on 2026-12-17 showed the slowest stations response at 22.96 s; the other four were 1.63–1.74 s. | Consistent with a cold start, but application and SQL timings need Render telemetry to confirm the cause. These are pre-deployment measurements, not a before/after production comparison. |
| Database / pooling | Schema indexes and Hikari configuration were inspected; no live `EXPLAIN ANALYZE` or pool telemetry was available. | No speculative indexes, Redis, or cache were added. |
| Repository hygiene | Build outputs and local-only Spring configuration were tracked. | Added ignore rules and removed them from the Git index while retaining the local config file. |

## Validation

- Frontend: `npm test` passed, 7/7; `npm run build` passed.
- Backend: `mvn clean test` compiled 152 Java source files successfully. The project currently has no backend test sources, so Maven reported “No tests to run”.
- Production bundle sizes are local compressed build outputs, not real network transfer measurements. Current Render, Railway, and browser network latency must be measured after deployment to report production before/after results.

## Staff account removal

Staff removal is authorization-checked by the API, limited to the Super Admin, audited, and revokes access tokens and staff roles. To preserve rental, review, and audit relationships, it suspends the account and anonymizes personal fields instead of deleting the user row. The Super Admin cannot remove their own or another Super Admin account from this operation.
