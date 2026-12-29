package com.shopcentral.catalog;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The N+1 and its fix, read off Hibernate's statistics instead of believed. Each test runs in a fresh
 * transaction, so nothing is already loaded.
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class QueryDesignTest {

    @Autowired
    private ProductEntityRepository products;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;

    @BeforeEach
    void countFromZero() {
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @Test
    @Order(1)
    void theNaiveListCostsOneQueryForTheProductsAndOneMoreForEachProductsVariants() {
        int variants = transaction.execute(status -> {
            int total = 0;
            for (ProductEntity product : products.findAllByOrderByPosition()) {
                total += product.variants().size();        // lazy: a SELECT per product
            }
            return total;
        });

        report("N+1 (findAllByOrderByPosition, then variants().size())", variants);
        // 1 + N. With 41 products nobody notices; with 4,000 the page takes seconds.
        assertThat(variants).isEqualTo(90);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1 + 41);
        assertThat(statistics.getCollectionFetchCount()).isEqualTo(41);
    }

    @Test
    @Order(2)
    void joinFetchLoadsTheProductsWithTheirVariantsInOneStatement() {
        int variants = transaction.execute(status -> products.findAllWithVariants().stream()
                .mapToInt(product -> product.variants().size()).sum());

        report("JOIN FETCH (findAllWithVariants)", variants);
        assertThat(variants).isEqualTo(90);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    @Order(3)
    void anEntityGraphFetchesAnAssociationWithoutWritingTheQuery() {
        int variants = transaction.execute(status ->
                products.findWithVariantsByKey("cotton-kurta").orElseThrow().variants().size());

        report("@EntityGraph (findWithVariantsByKey \"cotton-kurta\")", variants);
        assertThat(variants).isEqualTo(5);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    private void report(String label, int variants) {
        System.out.printf("%-56s %2d statements, %2d collection fetches, %2d variants%n", label,
                statistics.getPrepareStatementCount(), statistics.getCollectionFetchCount(), variants);
    }
}
