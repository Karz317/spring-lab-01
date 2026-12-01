# reactive-demo — Lab 13, task 5

A separate minimal Spring Boot 4.1 project with **Spring Reactive Web only** (Reactor Netty, port 8081).
Adding WebFlux to the catalogue would change nothing: with both web starters present Spring Boot uses MVC.

| Endpoint | Implementation | What it shows |
|---|---|---|
| `/slow` | `Mono.delay(300 ms)` | no thread waits; a few event-loop threads serve all connections |
| `/blocking` | `Thread.sleep(300)` inside the handler | blocks an event-loop thread; throughput collapses to about loops / 0.3 s |
| `/blocking-fixed` | the same sleep in `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` | recovers part of it; limited by the boundedElastic cap (10 × CPUs) |
| `/info` | — | CPU count, event-loop count, boundedElastic limits on this machine |

```bash
./mvnw spring-boot:run
oha -n 500 -c 50 http://127.0.0.1:8081/slow      # warm-up, discard
oha -n 2000 -c 100 http://127.0.0.1:8081/slow    # measure (variant 12: concurrency 100)
```
