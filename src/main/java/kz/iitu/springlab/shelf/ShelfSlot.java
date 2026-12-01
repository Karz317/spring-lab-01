package kz.iitu.springlab.shelf;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "shelf_slot")
public class ShelfSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shelf_id", nullable = false)
    private Shelf shelf;

    @Column(name = "slot_no", nullable = false)
    private int slotNo;

    @Column(name = "book_title", nullable = false, length = 200)
    private String bookTitle;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "min_quantity", nullable = false)
    private int minQuantity;

    protected ShelfSlot() {
    }

    public Long getId() { return id; }
    public Shelf getShelf() { return shelf; }
    public int getSlotNo() { return slotNo; }
    public String getBookTitle() { return bookTitle; }
    public int getQuantity() { return quantity; }
    public int getMinQuantity() { return minQuantity; }

    public boolean isLowStock() {
        return quantity < minQuantity;
    }

    public void setQuantity(int quantity) { this.quantity = quantity; }
}
