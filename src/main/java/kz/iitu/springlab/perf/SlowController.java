package kz.iitu.springlab.perf;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * lab13 task 4: an endpoint that only waits (variant 12: 300 ms), so a load test isolates
 * the effect of threads. It exists only in the "perf" profile.
 */
@RestController
@Profile("perf")
public class SlowController {

    private final long delayMillis;

    public SlowController(@Value("${app.slow.delay-ms:300}") long delayMillis) {
        this.delayMillis = delayMillis;
    }

    @GetMapping("/api/slow")
    public Map<String, Object> slow() throws InterruptedException {
        Thread.sleep(delayMillis);
        return Map.of("ok", true, "thread", Thread.currentThread().toString());
    }
}
