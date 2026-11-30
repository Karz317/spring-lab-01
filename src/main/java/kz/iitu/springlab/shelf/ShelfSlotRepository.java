package kz.iitu.springlab.shelf;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShelfSlotRepository extends JpaRepository<ShelfSlot, Long> {

    @Query("select s from ShelfSlot s where s.shelf.code = :code and s.slotNo = :slotNo")
    Optional<ShelfSlot> findSlot(@Param("code") String code, @Param("slotNo") int slotNo);

    @Query("select count(s) from ShelfSlot s where s.quantity < s.minQuantity")
    long countLowStock();

    @Query("select coalesce(sum(s.quantity), 0) from ShelfSlot s")
    long totalCopies();
}
