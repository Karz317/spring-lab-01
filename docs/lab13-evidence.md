# Lab 13 — evidence: caching, @Async, @Scheduled, virtual threads vs WebFlux

Kassymzhanov Arzum · IT1-2404IS · **variant 12**: `ShelfService.layout` · Redis; @Async stock-level alert;
@Scheduled daily statistics, cron 23:50; load test 300 ms · Tomcat pool 20 · concurrency 100.

Full report: [docs/lab13/report.md](lab13/report.md). Measured on 30 Nov 2026, 23:20–23:28, by `scripts/lab13/run-lab13.ps1`; every raw output is in `docs/lab13/raw/`.

| Machine | Value |
|---|---|
| CPU | AMD Ryzen 5 6600H, 6 cores / 12 logical processors |
| RAM | 15.2 GB |
| OS, JDK, build | Windows 10, Temurin 25.0.2, Maven 3.9.16, Spring Boot 4.1.1 |
| Load generator | oha 1.17.0, same machine as the server |
| Database | PostgreSQL (portable, port 15432), Flyway V1–V6 |

> **Deviation from the variant.** Docker Desktop did not start on this machine (`Docker Desktop is unable to
> start`, see `raw/env.txt`), so Redis could not run. The measured run therefore used
> `spring.cache.type=simple` (in-memory). The code and configuration are for Redis (`spring.cache.type: redis`,
> `compose.yaml` service `redis`, `ShelfLayout` is `Serializable`). The cache annotations, keys and eviction
> are identical, and the script switches to Redis automatically when `docker info` works.

## Task 4 and 5 — results table

Same command for every row: warm-up `oha -n 500 -c 50` (discarded), then **`oha -n 2000 -c 100`**.
The endpoint only sleeps 300 ms. Raw outputs: `raw/mvc-platform.txt`, `raw/mvc-virtual.txt`, `raw/webflux-*.txt`.

| Configuration | Concurrency | req/s | p50, ms | p99, ms | Errors |
|---|---|---|---|---|---|
| MVC, platform threads (pool of 20) | 100 | 66.2 | 1810 | 2129 | 0 |
| MVC, virtual threads | 100 | 328.2 | 303 | 322 | 0 |
| WebFlux, `Mono.delay` | 100 | 328.8 | 303 | 322 | 0 |
| WebFlux, `Thread.sleep` on the event loop | 100 | 39.5 | 2410 | 6029 | 0 |
| WebFlux, sleep on `boundedElastic` | 100 | 330.9 | 301 | 310 | 0 |

**Computed ceiling (task 4).** Little's law: throughput = threads in service / time per request
= 20 / 0.300 s = **66.7 req/s**. Measured 66.2 req/s, which is 99.2 % of the ceiling.

**Explanation with Little's law (L = λ · W).**
1. With 20 platform threads only 20 requests can be in the 300 ms sleep at once, so λ cannot exceed 20 / 0.3 = 66.7 req/s; the other 80 of the 100 connections wait in Tomcat's queue, so W = L / λ = 100 / 66.7 = 1.5 s — the measured average latency was 1.48 s (p50 1.81 s, because requests are served in waves of 20).
2. With virtual threads the pool limit disappears, so all 100 requests sleep at the same time and the limit moves to the load generator: λ = 100 / 0.3 s = 333 req/s, and we measured 328 with p50 equal to the sleep itself (303 ms).
3. `Mono.delay` holds no thread during the wait (a timer completes the request on `parallel-1`), so WebFlux reaches the same 100 / 0.3 = 333 bound as virtual threads, with the same p50 and p99.
4. `Thread.sleep` inside a WebFlux handler blocks a Reactor Netty event loop; this machine has 12 loops (`raw/reactive-info.json`), so the prediction is 12 / 0.3 = 40 req/s, and we measured 39.5.
5. Moving the sleep to `boundedElastic` gives the blocking work up to 10 × 12 = 120 threads; because 120 is more than our 100 concurrent requests, λ goes back to 100 / 0.3 = 333 and we measured 331.

**What surprised me.**
- `boundedElastic` recovered **all** the throughput here, not only part of it. That is a consequence of this
  machine: the cap is 10 threads per CPU = 120, and the variant's concurrency is 100. With more than 120
  concurrent requests, or a machine with 8 logical CPUs (cap 80 → 80 / 0.3 = 267 req/s), it would recover only
  part, and the extra requests would wait in its queue (up to 100 000 tasks).
- The blocking WebFlux run has a long tail: p99 6.0 s and slowest 11.2 s, although the average is 2.5 s.
  Connections are pinned to an event loop when they are accepted, so some loops got more of the 100
  connections than others, and their requests waited longer.
- The platform run's p10 is 0.302 s: the first 20 requests of each wave did not queue at all.

## Task 1 — cache (`ShelfService.layout`, cache `shelves`, key = shelf code)

From `raw/app-features.log` (`logging.level.org.hibernate.SQL=debug`) and `raw/features-steps.txt`:

| Time | Request | Log |
|---|---|---|
| 23:22:19.780 | `GET /api/shelves/A1` (first) | `cache miss: building layout of shelf A1` + `select distinct ... from shelf ... left join shelf_slot` |
| 23:22:20.408 | `GET /api/shelves/A1` (second) | **no SQL** |
| 23:22:20.999 | `PUT /api/shelves/A1/location` → 204 | `select ... where code=?` + `update shelf set ... location=?`, entry evicted |
| 23:22:21.597 | `GET /api/shelves/A1` | `cache miss` + the select again; body shows `"location":"Reading hall, row A (moved)"` |

The cached value is the `ShelfLayout` record (a DTO), never the `Shelf` entity. Both write paths
(`relocate`, `updateStock`) carry `@CacheEvict(key = "#code")`. `ShelfCacheTests` proves the same
with Hibernate statistics: the second read prepares 0 statements.
`GET /actuator/caches` (admin) returned the cache `shelves`. With Redis running, the defence check is
`docker compose -p lab13 exec redis redis-cli KEYS "shelves*"` → `shelves::A1`, and `TTL shelves::A1` → ≤ 600 s.

## Task 2 — @Async stock-level alert

Executor: `spring.task.execution` core 4, max 8, queue 50, threads `async-*`. The alert sleeps 2 s.
`curl -w "%{time_total}"` on `POST /api/shelves/A1/slots/3/alert` (`raw/async-timings.csv`):

| Call | time_total, s | Thread of the request | Thread of the alert |
|---|---|---|---|
| through the proxy (`mode=proxy`) | 0.028, 0.009, 0.008 | `http-nio-…-exec-1/4/10` | `async-1`, `async-2`, `async-3` |
| self-invocation (`mode=self`) | 2.022, 2.017, 2.017 | `http-nio-…-exec-3/7/1` | the same `http-nio-…` thread |

Self-invocation: `stockLevelAlertViaSelfInvocation` calls `this.stockLevelAlert(...)`; `this` is the target
object, not the Spring proxy, so the `@Async` advice never runs and the caller waits the full 2 s.
A stock update that drops slot 1 below its minimum answered `204` in **0.018 s**; its alert ran on `async-4`
and read the committed quantity two seconds later (`Effective Java on A1: 1 left, minimum 2`).
The method takes the slot **id**, not the entity: it runs on another thread, after the request's
transaction and persistence context are closed.

## Task 3 — @Scheduled daily statistics

`@Scheduled(cron = "${app.stats.cron:0 50 23 * * *}", zone = "${app.stats.zone:Asia/Almaty}")`.
For the demonstration the cron was overridden to `0/20 * * * * *`:

```
23:22:20.027 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=1, copies=15 (thread sched-1)
23:22:40.008 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=1, copies=15 (thread sched-1)
23:23:00.007 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=2, copies=11 (thread sched-1)
23:23:20.007 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=2, copies=11 (thread sched-1)
```

## Tests and security

- Catalogue `mvn clean verify`: 56 tests, 0 failures (`raw/build-catalogue.log`), including
  `ShelfCacheTests` (4), `StockAlertAsyncTests` (2), `ShelfApiSecurityTests` (8).
- `reactive-demo`: 3 tests, 0 failures. Lab 12 project: 51 tests, 2 skipped (Testcontainers, no Docker).
- `/api/slow` and the chain that permits it exist only in the `perf` profile; in the merged code
  `GET /api/slow` is denied (`ShelfApiSecurityTests.slowEndpointIsDeniedOutsideThePerfProfile`).

## Which model for the catalogue

**Spring MVC with virtual threads.** It reached the same 328 req/s as WebFlux on this workload, while the
catalogue keeps its blocking stack: JPA/Hibernate, JDBC, Thymeleaf, Spring Security with sessions and CSRF.
WebFlux would need R2DBC instead of JPA and a reactive security chain, and one forgotten blocking call
(as `/blocking` shows) cuts throughput to 40 req/s. WebFlux pays off for streaming or many long-lived
connections, which the catalogue does not have.

## Short answers for the defence

- **Two instances, a title corrected on A.** With Redis both instances share one cache: the eviction on A
  removes the key for B too, so B reads the new value. With Caffeine, B would serve the old layout until its
  own TTL (10 min) expired; then I would use Redis or publish an eviction event.
- **55 slow tasks, core 4, max 8, queue 50.** 4 threads start, 50 tasks wait in the queue; the queue is full,
  so the 55th creates a 5th thread. 5 run, 50 wait, none rejected. A 59th task would be rejected
  (`TaskRejectedException`). With virtual threads enabled, Boot uses a virtual-thread executor and the pool
  settings no longer apply.
- **Limit with virtual threads.** The 300 ms sleep times the 100 concurrent connections of the load generator:
  100 / 0.3 = 333 req/s. If `/api/slow` queried PostgreSQL, the limit would be the Hikari pool
  (10 connections by default): 10 / query time.

## Reproduce

```bat
:: Docker Desktop running (PostgreSQL + Redis), or without Docker (portable PostgreSQL, in-memory cache)
scripts\lab13\run-lab13.cmd
:: only reactive-demo and lab 12 again
powershell -ExecutionPolicy Bypass -File scripts\lab13\run-lab13.ps1 -Part reactive
```
