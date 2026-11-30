package kz.iitu.testinglab.task;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends JpaRepository<Task, Long> {

    /** Derived query: tasks with the given completion status, paged and sorted. */
    Page<Task> findByCompleted(boolean completed, Pageable pageable);

    /** Custom JPQL query: case-insensitive title search, oldest first. */
    @Query("""
            select t from Task t
            where lower(t.title) like lower(concat('%', :text, '%'))
            order by t.createdAt asc, t.id asc
            """)
    List<Task> searchByTitle(@Param("text") String text);
}
