package kz.iitu.springlab.shelf;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/** JPA entity. Never cached: ShelfService caches the ShelfLayout DTO instead. */
@Entity
@Table(name = "shelf")
public class Shelf {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 100)
    private String location;

    @Column(nullable = false)
    private int capacity;

    @OneToMany(mappedBy = "shelf", fetch = FetchType.LAZY)
    @OrderBy("slotNo ASC")
    private List<ShelfSlot> slots = new ArrayList<>();

    protected Shelf() {
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLocation() { return location; }
    public int getCapacity() { return capacity; }
    public List<ShelfSlot> getSlots() { return slots; }

    public void setLocation(String location) { this.location = location; }
}
