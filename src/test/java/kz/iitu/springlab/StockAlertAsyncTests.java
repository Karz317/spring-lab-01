package kz.iitu.springlab;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import kz.iitu.springlab.shelf.ShelfSlotRepository;
import kz.iitu.springlab.shelf.StockAlertService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** lab13 task 2: through the proxy the alert runs on async-*, by self-invocation on the caller's thread. */
@SpringBootTest
@ActiveProfiles("test")
class StockAlertAsyncTests {
    @Autowired StockAlertService alerts;
    @Autowired ShelfSlotRepository slots;

    @Test
    void alertRunsOnTheAsyncExecutor() throws Exception {
        long slotId = slots.findSlot("A1", 3).orElseThrow().getId();

        CompletableFuture<String> future = alerts.stockLevelAlert(slotId);

        assertThat(future.isDone()).isFalse(); // returned before the 100 ms delay elapsed
        assertThat(future.get(5, TimeUnit.SECONDS)).startsWith("async-");
    }

    @Test
    void selfInvocationBypassesTheProxy() throws Exception {
        long slotId = slots.findSlot("A1", 3).orElseThrow().getId();

        CompletableFuture<String> future = alerts.stockLevelAlertViaSelfInvocation(slotId);

        assertThat(future.isDone()).isTrue(); // the caller already waited for the whole delay
        assertThat(future.get()).isEqualTo(Thread.currentThread().getName());
    }
}
