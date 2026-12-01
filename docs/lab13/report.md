# Laboratory Work 13 — Caching, Async, Scheduling and Concurrency Models

Dec 1, 2026 · Kassymzhanov Arzum

International Information Technology University · Department of Information Systems

| Course and submission | Details |
| --- | --- |
| Course | RWPSF 3305 — Web Application Development with Spring Framework |
| Laboratory work | 13 — Caching, Async, Scheduling, Virtual Threads vs WebFlux |
| Student | Kassymzhanov Arzum |
| Group | IT1-2404IS |
| Variant | 12: `ShelfService.layout` · Redis; @Async stock-level alert; @Scheduled daily statistics, cron 23:50; load test 300 ms · Tomcat pool 20 · concurrency 100 |
| Repository | [Karz317/spring-lab-01](https://github.com/Karz317/spring-lab-01), branch `lab13` |

## Aim and result

I added a cache, an asynchronous task and a scheduled job to the catalogue, then measured how platform threads, virtual threads and WebFlux handle a slow endpoint. All three features work as required, and every measured throughput is within 1.2 % of the value Little's law predicts.

- Platform threads (pool of 20) reached **66.2 req/s** against a computed ceiling of **66.7 req/s**.
- Virtual threads and non-blocking WebFlux both reached about **328 req/s**, the limit set by 100 concurrent requests.
- Blocking the WebFlux event loop dropped throughput to **39.5 req/s**; moving the work to `boundedElastic` restored **330.9 req/s**.

All numbers were measured on 30 November 2026 by `scripts/lab13/run-lab13.ps1`; the raw outputs are in `docs/lab13/raw/`.

## Environment

The server and the load generator ran on the same laptop.

| Component | Value |
| --- | --- |
| CPU | AMD Ryzen 5 6600H, 6 cores / 12 logical processors |
| RAM | 15.2 GB |
| OS, JDK | Windows 10, Temurin JDK 25.0.2 |
| Build | Maven 3.9.16, Spring Boot 4.1.1 |
| Load generator | oha 1.17.0 |
| Database | PostgreSQL (portable, port 15432), schema by Flyway V1–V6 |

**Deviation from the variant.** Docker Desktop did not start on this machine (`Docker Desktop is unable to start`), so the Redis container could not run. The measured run used `spring.cache.type=simple`, an in-memory cache. The code and configuration target Redis: `spring.cache.type: redis`, a `redis:7-alpine` service in `compose.yaml`, and a `Serializable` cached record. Cache annotations, keys and eviction are the same for both stores, and the run script switches to Redis automatically when `docker info` succeeds.

## Task 1 — Cache for ShelfService.layout

The second identical read of a shelf issues no SQL, and each update evicts the entry so the next read queries the database again.

**Implementation.** Shelves and their slots are stored in PostgreSQL (Flyway `V6__shelves.sql`). `GET /api/shelves/{code}` calls `ShelfService.layout`, which is annotated `@Cacheable(cacheNames = "shelves", key = "#code")`. The cached value is the `ShelfLayout` record, a DTO, never the `Shelf` entity. Both write paths, `relocate` and `updateStock`, carry `@CacheEvict(key = "#code")`. Caching is enabled in `CacheConfiguration`, which also logs Redis errors and falls back to the database instead of failing the request.

**Evidence** (`raw/app-features.log` with `logging.level.org.hibernate.SQL=debug`):

| Time | Request | What the log shows |
| --- | --- | --- |
| 23:22:19.780 | `GET /api/shelves/A1` (first) | `cache miss` and one `select distinct ... from shelf left join shelf_slot` |
| 23:22:20.408 | `GET /api/shelves/A1` (second) | no SQL |
| 23:22:20.999 | `PUT /api/shelves/A1/location` → 204 | `select ... where code=?`, `update shelf set ... location=?`; entry evicted |
| 23:22:21.597 | `GET /api/shelves/A1` | `cache miss` and the select again; the body shows the new location |

`GET /actuator/caches` (admin only) listed the cache `shelves`. The test `ShelfCacheTests` proves the same behaviour with Hibernate statistics: the second read prepares zero statements. With Redis running, the check from outside is `redis-cli KEYS "shelves*"` (key `shelves::A1`) and `TTL shelves::A1` (at most 600 s, the configured time-to-live).

## Task 2 — @Async stock-level alert

Through the Spring proxy the request returns in about 10 ms and the alert runs on an `async-*` thread; by self-invocation the same call blocks the request for the full 2 s.

**Implementation.** `StockAlertService.stockLevelAlert(long slotId)` is `@Async`; the 2 s sleep stands in for a slow mail or SMS gateway. The executor is Spring Boot's `applicationTaskExecutor`: core 4, max 8, queue 50, thread prefix `async-`. `ShelfService.updateStock` calls the alert when a slot drops below its minimum. The method takes the slot **id**, not the entity, because it runs on another thread after the request's transaction and persistence context are closed; it reads the slot in its own read-only transaction after the caller has committed.

**Evidence** — `curl -w "%{time_total}"` on `POST /api/shelves/A1/slots/3/alert` (`raw/async-timings.csv`):

| Call | time_total, s | Request thread | Alert thread |
| --- | --- | --- | --- |
| Through the proxy (`mode=proxy`) | 0.028 · 0.009 · 0.008 | `http-nio-…-exec-1/4/10` | `async-1`, `async-2`, `async-3` |
| Self-invocation (`mode=self`) | 2.022 · 2.017 · 2.017 | `http-nio-…-exec-3/7/1` | the same `http-nio-…` thread |

A stock update that dropped slot 1 below its minimum answered `204` in 0.018 s; its alert ran on `async-4` and reported "Effective Java on A1: 1 left, minimum 2" two seconds later.

**Self-invocation.** `stockLevelAlertViaSelfInvocation` calls `this.stockLevelAlert(...)`. `this` is the target object, not the Spring proxy, so the `@Async` advice never runs and the caller waits for the whole delay on its own thread. `StockAlertAsyncTests` checks both cases.

## Task 3 — @Scheduled daily statistics

The job runs on the scheduler thread `sched-1` exactly at the configured times.

**Implementation.** `DailyStatisticsJob.dailyStatistics()` is annotated `@Scheduled(cron = "${app.stats.cron:0 50 23 * * *}", zone = "${app.stats.zone:Asia/Almaty}")`. A cron trigger fits a daily report at a fixed wall-clock time, and the explicit zone keeps 23:50 tied to Almaty time whatever time zone the server runs in. It logs the number of shelves, slots, low-stock slots and copies in a read-only transaction. For the demonstration the cron was overridden from the command line to every 20 seconds (`--app.stats.cron="0/20 * * * * *"`).

**Evidence** (`raw/app-features.log`):

```text
23:22:20.027 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=1, copies=15
23:22:40.008 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=1, copies=15
23:23:00.007 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=2, copies=11
23:23:20.007 [sched-1] daily statistics: shelves=2, slots=5, low-stock slots=2, copies=11
```

The change between 23:22:40 and 23:23:00 comes from the stock update in task 2: slot 1 dropped from 5 copies to 1, so low-stock slots went from 1 to 2 and copies from 15 to 11.

## Tasks 4 and 5 — Platform threads, virtual threads and WebFlux

Every configuration served all 2000 requests without errors, and each throughput matches the Little's law prediction within 1.2 %.

**Method.** The endpoint only sleeps 300 ms. In the catalogue it is `GET /api/slow` in the `perf` profile (Tomcat pool 20); in the separate project `reactive-demo/` (Spring Reactive Web only, Reactor Netty, port 8081) it is `/slow`, `/blocking` and `/blocking-fixed`. Every row used the same command: a warm-up of `oha -n 500 -c 50` that was discarded, then `oha -n 2000 -c 100`.

| Configuration | Concurrency | req/s | p50, ms | p99, ms | Errors |
| --- | --- | --- | --- | --- | --- |
| MVC, platform threads (pool of 20) | 100 | 66.2 | 1810 | 2129 | 0 |
| MVC, virtual threads | 100 | 328.2 | 303 | 322 | 0 |
| WebFlux, `Mono.delay` | 100 | 328.8 | 303 | 322 | 0 |
| WebFlux, `Thread.sleep` on the event loop | 100 | 39.5 | 2410 | 6029 | 0 |
| WebFlux, sleep on `boundedElastic` | 100 | 330.9 | 301 | 310 | 0 |

**Computed ceiling.** Little's law, L = λ · W, gives the platform-thread limit: λ = 20 threads / 0.300 s = **66.7 req/s**. The measurement, 66.2 req/s, is 99.2 % of it; the rest is time spent outside the sleep (HTTP parsing, the security filters, JSON).

**Explanation with Little's law.**

1. With 20 platform threads only 20 requests can be in the 300 ms sleep at once, so λ cannot exceed 66.7 req/s; the other 80 of the 100 connections queue, and W = L / λ = 100 / 66.7 = 1.5 s, which matches the measured average latency of 1.48 s.
2. Virtual threads remove the pool limit, so all 100 requests sleep at the same time and the limit moves to the load generator: λ = 100 / 0.3 s = 333 req/s, measured 328, with p50 equal to the sleep itself.
3. `Mono.delay` holds no thread while waiting (a timer completes the request on `parallel-1`), so WebFlux reaches the same 100 / 0.3 = 333 bound with the same p50 and p99.
4. `Thread.sleep` in a WebFlux handler blocks a Reactor Netty event loop; this machine has 12 loops, so the prediction is 12 / 0.3 = 40 req/s, and the measurement is 39.5.
5. Moving the sleep to `boundedElastic` gives the blocking work up to 10 × 12 = 120 threads; 120 is more than the 100 concurrent requests, so λ returns to 333 and the measurement is 331.

**What surprised me.**

- `boundedElastic` recovered **all** of the throughput, although the assignment expects only part. The reason is this machine: the cap is 10 threads per logical CPU, 120 here, and the variant's concurrency is 100. With more than 120 concurrent requests, or on a laptop with 8 logical CPUs (cap 80, so 80 / 0.3 = 267 req/s), only part would be recovered and the rest would wait in its queue of up to 100 000 tasks.
- The blocking WebFlux run has a long tail: p99 is 6.0 s and the slowest request took 11.2 s, while the average was 2.5 s. A connection stays on the event loop that accepted it, so loops that received more of the 100 connections served their requests later.
- In the platform run the fastest 10 % finished in 0.302 s: the first 20 requests of each wave did not queue at all.

## Choice for the catalogue, tests and security

**Choice: Spring MVC with virtual threads.** On this workload it reached the same 328 req/s as WebFlux, and the catalogue keeps its blocking stack unchanged: JPA/Hibernate over JDBC, Thymeleaf pages and Spring Security with sessions and CSRF.

- For WebFlux: it serves many slow or long-lived connections with a handful of threads, which would matter for streaming or server-sent events.
- Against: the catalogue would need R2DBC instead of JPA and a reactive security chain, which is a rewrite of labs 8–10.
- Against: one forgotten blocking call stalls an event loop; `/blocking` shows the cost, 39.5 req/s instead of 329.

**Tests.** `mvn clean verify` on the catalogue: 56 tests, 0 failures. The new ones are `ShelfCacheTests` (4: no SQL on the second read, the DTO is cached, both write paths evict), `StockAlertAsyncTests` (2: `async-` thread through the proxy, caller's thread by self-invocation) and `ShelfApiSecurityTests` (8). `reactive-demo`: 3 tests, 0 failures.

**Security of /api/slow.** The endpoint and the security chain that permits it are both annotated `@Profile("perf")`. In every other profile neither exists, so the main chain's `denyAll()` applies; `ShelfApiSecurityTests.slowEndpointIsDeniedOutsideThePerfProfile` checks that `GET /api/slow` returns 403 in the merged code. The shelf API itself requires `USER` to read and `ADMIN` with a CSRF token to write.

## Answers to the defence questions

1. **Two instances, a title corrected on A.** My variant uses Redis, a cache shared by both instances: the eviction on A removes `shelves::A1` for B too, so B reads the new value at once. With Caffeine each instance has its own cache, so B would return the old layout until its own time-to-live (10 min) expires; the fix is a shared cache or an eviction message to all instances.
2. **Why the identifier, not the entity.** The async method runs on another thread after the request's transaction and persistence context are closed; a detached entity could be stale or throw `LazyInitializationException`. With the id it reads the committed state in its own transaction.
3. **55 slow tasks, queue 50, max 8 (core 4).** 4 threads start, 50 tasks wait in the queue; once the queue is full the 55th task creates a 5th thread. So 5 run, 50 wait and none is rejected; a 59th task would be rejected with `TaskRejectedException`.
4. **Ceiling for the platform run.** 20 / 0.3 s = 66.7 req/s; measured 66.2. It is below the ceiling because each request also spends time outside the sleep, in HTTP parsing, the security filters and JSON writing.
5. **Limit with virtual threads.** The 100 concurrent requests of the load generator: 100 / 0.3 s = 333 req/s. If `/api/slow` queried PostgreSQL, the limit would be the Hikari connection pool (10 by default): 10 / query time.
6. **Collapse of /blocking in numbers.** 12 event-loop threads (12 logical CPUs) / 0.3 s = 40 req/s predicted, 39.5 measured.
7. **Why boundedElastic recovers only part.** It is capped at 10 threads per CPU and queues the rest. Here the cap is 120 and concurrency was 100, so it recovered all of the throughput; above 120 concurrent requests, or on a machine with fewer cores, it would recover only part.
8. **Move the catalogue to WebFlux?** For: fewer threads for many slow connections. Against: JPA, Thymeleaf and session security would all need reactive replacements, and one blocking call cuts throughput to the event-loop count ÷ delay. Virtual threads give the same throughput without the rewrite.

## Conclusion

Caching the DTO returned by `ShelfService.layout` removed the database query from repeated reads, and evicting on every write kept the data correct. `@Async` moved the 2-second stock alert off the request thread, and the self-invocation demo showed that the annotation works only through the Spring proxy. The cron trigger with an explicit zone ran the statistics job at fixed wall-clock times on the scheduler thread. The load tests confirmed Little's law on every configuration: a pool of 20 threads cannot serve more than 20 / 0.3 = 66.7 requests per second, while virtual threads and non-blocking WebFlux reached the 333 req/s limit set by the client. Blocking an event loop is the expensive mistake of the reactive model: throughput fell to 12 / 0.3 = 40 req/s. For the catalogue, virtual threads give the same result as WebFlux and keep the existing code.

## How to reproduce

```bat
:: build, tests and every measurement (Docker Desktop: PostgreSQL + Redis; without Docker: portable PostgreSQL, in-memory cache)
scripts\lab13\run-lab13.cmd
:: start the catalogue (port 8080) and reactive-demo (port 8081) for the demonstration
scripts\lab13\start-demo.cmd
```

Raw measurements, logs and the evidence file: `docs/lab13/raw/`, [`docs/lab13-evidence.md`](../lab13-evidence.md).
