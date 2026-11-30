package kz.iitu.springlab.shelf;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shelves")
public class ShelfApiController {

    public record LocationChange(@NotBlank @Size(max = 100) String location) {
    }

    public record StockChange(@NotNull @Min(0) Integer quantity) {
    }

    private final ShelfService shelves;
    private final ShelfSlotRepository slots;
    private final StockAlertService alerts;

    public ShelfApiController(ShelfService shelves, ShelfSlotRepository slots, StockAlertService alerts) {
        this.shelves = shelves;
        this.slots = slots;
        this.alerts = alerts;
    }

    /** Cached read (Redis). */
    @GetMapping("/{code}")
    public ShelfLayout layout(@PathVariable String code) {
        return shelves.layout(code);
    }

    @PutMapping("/{code}/location")
    public ResponseEntity<Void> relocate(@PathVariable String code, @Valid @RequestBody LocationChange change) {
        shelves.relocate(code, change.location());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{code}/slots/{slotNo}/quantity")
    public ResponseEntity<Void> updateStock(@PathVariable String code, @PathVariable int slotNo,
                                            @Valid @RequestBody StockChange change) {
        shelves.updateStock(code, slotNo, change.quantity());
        return ResponseEntity.noContent().build();
    }

    /**
     * Triggers the stock-level alert. mode=proxy (default) goes through the Spring proxy and returns
     * at once; mode=self uses self-invocation and blocks the request thread for the whole delay.
     */
    @PostMapping("/{code}/slots/{slotNo}/alert")
    public ResponseEntity<Map<String, Object>> alert(@PathVariable String code, @PathVariable int slotNo,
                                                     @RequestParam(defaultValue = "proxy") String mode) {
        long slotId = slots.findSlot(code, slotNo)
                .orElseThrow(() -> new ShelfNotFoundException(code, slotNo)).getId();
        boolean self = "self".equals(mode);
        if (self) {
            alerts.stockLevelAlertViaSelfInvocation(slotId);
        } else {
            alerts.stockLevelAlert(slotId);
        }
        return ResponseEntity.accepted().body(Map.of(
                "slotId", slotId,
                "mode", self ? "self" : "proxy",
                "requestThread", Thread.currentThread().getName()));
    }
}
