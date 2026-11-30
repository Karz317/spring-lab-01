package kz.iitu.springlab.shelf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Variant 12: ShelfService.layout is cached in Redis (cache "shelves", key = shelf code).
 * The cached value is the ShelfLayout DTO, never the JPA entity.
 * Every write path evicts the entry of the shelf it changes.
 */
@Service
@CacheConfig(cacheNames = "shelves")
public class ShelfService {
    private static final Logger log = LoggerFactory.getLogger(ShelfService.class);

    private final ShelfRepository shelves;
    private final ShelfSlotRepository slots;
    private final StockAlertService alerts;

    public ShelfService(ShelfRepository shelves, ShelfSlotRepository slots, StockAlertService alerts) {
        this.shelves = shelves;
        this.slots = slots;
        this.alerts = alerts;
    }

    @Cacheable(key = "#code", unless = "#result == null")
    @Transactional(readOnly = true)
    public ShelfLayout layout(String code) {
        log.info("cache miss: building layout of shelf {} from the database", code);
        return shelves.findLayoutByCode(code)
                .map(ShelfLayout::of)
                .orElseThrow(() -> new ShelfNotFoundException(code));
    }

    /** Write path 1: the shelf is moved. */
    @CacheEvict(key = "#code")
    @Transactional
    public void relocate(String code, String location) {
        Shelf shelf = shelves.findByCode(code).orElseThrow(() -> new ShelfNotFoundException(code));
        shelf.setLocation(location);
    }

    /** Write path 2: stock changes; a slot that falls below its minimum raises an async alert. */
    @CacheEvict(key = "#code")
    @Transactional
    public void updateStock(String code, int slotNo, int quantity) {
        ShelfSlot slot = slots.findSlot(code, slotNo)
                .orElseThrow(() -> new ShelfNotFoundException(code, slotNo));
        slot.setQuantity(quantity);
        if (slot.isLowStock()) {
            // pass the identifier, not the entity: the alert runs on another thread,
            // outside this transaction and after this persistence context is closed
            alerts.stockLevelAlert(slot.getId());
        }
    }
}
