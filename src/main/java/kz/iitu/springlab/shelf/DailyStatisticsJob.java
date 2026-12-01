package kz.iitu.springlab.shelf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Variant 12 @Scheduled job: daily statistics at 23:50, Almaty time.
 * The cron and zone are properties so the defence can run it every 20 seconds:
 * --app.stats.cron="0/20 * * * * *"
 */
@Component
public class DailyStatisticsJob {
    private static final Logger log = LoggerFactory.getLogger(DailyStatisticsJob.class);

    private final ShelfRepository shelves;
    private final ShelfSlotRepository slots;

    public DailyStatisticsJob(ShelfRepository shelves, ShelfSlotRepository slots) {
        this.shelves = shelves;
        this.slots = slots;
    }

    @Scheduled(cron = "${app.stats.cron:0 50 23 * * *}", zone = "${app.stats.zone:Asia/Almaty}")
    @Transactional(readOnly = true)
    public void dailyStatistics() {
        log.info("daily statistics: shelves={}, slots={}, low-stock slots={}, copies={} (thread {})",
                shelves.count(), slots.count(), slots.countLowStock(), slots.totalCopies(),
                Thread.currentThread().getName());
    }
}
