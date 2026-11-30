package kz.iitu.reactivedemo;

import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** Same 300 ms delay (variant 12), three implementations. */
@RestController
class SlowReactiveController {

    private final Duration delay;

    SlowReactiveController(@Value("${app.slow.delay-ms:300}") long delayMillis) {
        this.delay = Duration.ofMillis(delayMillis);
    }

    /** Non-blocking: a timer completes the Mono; no thread waits during the 300 ms. */
    @GetMapping("/slow")
    Mono<Map<String, Object>> slow() {
        return Mono.delay(delay)
                .map(t -> Map.of("ok", true, "thread", Thread.currentThread().getName()));
    }

    /** The mistake: blocking code pasted into a reactive app holds an event-loop thread for 300 ms. */
    @GetMapping("/blocking")
    Mono<Map<String, Object>> blocking() throws InterruptedException {
        Thread.sleep(delay);
        return Mono.just(Map.of("ok", true, "thread", Thread.currentThread().getName()));
    }

    /** The fix: the same sleep, moved off the event loop onto Reactor's boundedElastic pool. */
    @GetMapping("/blocking-fixed")
    Mono<Map<String, Object>> blockingFixed() {
        return Mono.fromCallable(() -> {
                    Thread.sleep(delay);
                    return Map.<String, Object>of("ok", true, "thread", Thread.currentThread().getName());
                })
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** Facts needed to explain the numbers: CPU count and the scheduler limits on this machine. */
    @GetMapping("/info")
    Map<String, Object> info() {
        int cpus = Runtime.getRuntime().availableProcessors();
        return Map.of(
                "availableProcessors", cpus,
                "reactorNettyIoWorkerCount", System.getProperty("reactor.netty.ioWorkerCount",
                        "default = max(availableProcessors, 4) = " + Math.max(cpus, 4)),
                "boundedElasticThreadCap", Schedulers.DEFAULT_BOUNDED_ELASTIC_SIZE,
                "boundedElasticQueueCap", Schedulers.DEFAULT_BOUNDED_ELASTIC_QUEUESIZE);
    }
}
