package kz.iitu.springlab.shelf;

import java.io.Serializable;
import java.util.List;

/**
 * The DTO returned by GET /api/shelves/{code} and stored in Redis.
 * Records of serialisable components are Serializable, which the default
 * JDK serialiser of RedisCacheManager requires.
 */
public record ShelfLayout(String code, String location, int capacity, int used,
                          List<Slot> slots) implements Serializable {

    public record Slot(int slotNo, String bookTitle, int quantity, int minQuantity,
                       boolean lowStock) implements Serializable {
    }

    static ShelfLayout of(Shelf shelf) {
        List<Slot> slots = shelf.getSlots().stream()
                .map(s -> new Slot(s.getSlotNo(), s.getBookTitle(), s.getQuantity(),
                        s.getMinQuantity(), s.isLowStock()))
                .toList();
        return new ShelfLayout(shelf.getCode(), shelf.getLocation(), shelf.getCapacity(),
                slots.size(), List.copyOf(slots));
    }
}
