package kz.iitu.springlab.shelf;

public class ShelfNotFoundException extends RuntimeException {
    public ShelfNotFoundException(String code) {
        super("Shelf " + code + " was not found");
    }

    public ShelfNotFoundException(String code, int slotNo) {
        super("Slot " + slotNo + " on shelf " + code + " was not found");
    }
}
