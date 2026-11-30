package kz.iitu.springlab;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import kz.iitu.springlab.shelf.ShelfLayout;
import kz.iitu.springlab.shelf.ShelfService;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.ActiveProfiles;

/** lab13 task 1: the second read issues no SQL; each write path evicts. Counted with Hibernate statistics. */
@SpringBootTest
@ActiveProfiles("test")
class ShelfCacheTests {
    @Autowired ShelfService shelves;
    @Autowired CacheManager cacheManager;
    @Autowired EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void reset() {
        cacheManager.getCache("shelves").clear();
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @Test
    void secondIdenticalReadIssuesNoSql() {
        ShelfLayout first = shelves.layout("A1");
        long afterFirst = statistics.getPrepareStatementCount();
        ShelfLayout second = shelves.layout("A1");

        assertThat(afterFirst).isPositive();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(afterFirst);
        assertThat(second).isEqualTo(first);
        assertThat(first.slots()).hasSize(3);
    }

    @Test
    void cacheHoldsTheDtoNotTheEntity() {
        shelves.layout("A1");

        Cache.ValueWrapper cached = cacheManager.getCache("shelves").get("A1");
        assertThat(cached).isNotNull();
        assertThat(cached.get()).isInstanceOf(ShelfLayout.class);
    }

    @Test
    void relocateEvictsSoTheNextReadQueriesAgain() {
        shelves.layout("B2");
        shelves.relocate("B2", "Moved by the cache test");
        long beforeRead = statistics.getPrepareStatementCount();

        ShelfLayout reread = shelves.layout("B2");

        assertThat(statistics.getPrepareStatementCount()).isGreaterThan(beforeRead);
        assertThat(reread.location()).isEqualTo("Moved by the cache test");
    }

    @Test
    void stockUpdateEvictsToo() {
        shelves.layout("B2");
        shelves.updateStock("B2", 2, 7);

        assertThat(cacheManager.getCache("shelves").get("B2")).isNull();
        assertThat(shelves.layout("B2").slots().get(1).quantity()).isEqualTo(7);
    }
}
