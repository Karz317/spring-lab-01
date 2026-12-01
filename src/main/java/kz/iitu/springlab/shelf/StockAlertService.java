package kz.iitu.springlab.shelf;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Variant 12 @Async task: the stock-level alert. The sleep stands in for a slow mail/SMS gateway. */
@Service
public class StockAlertService {
    private static final Logger log = LoggerFactory.getLogger(StockAlertService.class);

    private final ShelfSlotRepository slots;
    private final TransactionTemplate readOnly;
    private final Duration delay;

    public StockAlertService(ShelfSlotRepository slots, PlatformTransactionManager transactionManager,
                             @Value("${app.stock-alert.delay:2s}") Duration delay) {
        this.slots = slots;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
        this.delay = delay;
    }

    /** Runs on an async- thread when called through the Spring proxy. Returns the thread name. */
    @Async
    public CompletableFuture<String> stockLevelAlert(long slotId) {
        String thread = Thread.currentThread().getName();
        log.info("sending stock-level alert for slot {} on {}", slotId, thread);
        sleep(delay);
        // read the slot only now, in its own transaction, after the caller has committed
        String text = readOnly.execute(status -> slots.findById(slotId)
                .map(s -> s.getBookTitle() + " on " + s.getShelf().getCode()
                        + ": " + s.getQuantity() + " left, minimum " + s.getMinQuantity())
                .orElse("slot " + slotId + " no longer exists"));
        log.info("stock-level alert sent: {} (thread {})", text, thread);
        return CompletableFuture.completedFuture(thread);
    }

    /**
     * The deliberate mistake for the defence: a call from inside the same class
     * goes through "this", not through the proxy, so @Async is ignored and the
     * caller waits for the whole delay on its own thread.
     */
    public CompletableFuture<String> stockLevelAlertViaSelfInvocation(long slotId) {
        log.info("self-invocation: calling stockLevelAlert on {}", Thread.currentThread().getName());
        return this.stockLevelAlert(slotId);
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
