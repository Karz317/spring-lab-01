package kz.iitu.springlab.shelf;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShelfRepository extends JpaRepository<Shelf, Long> {

    /** One select with the slots joined in, so building the layout needs no lazy loading. */
    @Query("select distinct s from Shelf s left join fetch s.slots where s.code = :code")
    Optional<Shelf> findLayoutByCode(@Param("code") String code);

    Optional<Shelf> findByCode(String code);
}
