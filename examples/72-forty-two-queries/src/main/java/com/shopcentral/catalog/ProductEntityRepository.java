package com.shopcentral.catalog;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** Spring Data's repository of {@link ProductEntity}: the aggregate's root, so the only door to its variants. */
public interface ProductEntityRepository extends JpaRepository<ProductEntity, String> {

    /** The naive list: the products only. Each product's variants are fetched later, one SELECT per product. */
    List<ProductEntity> findAllByOrderByPosition();

    /**
     * {@code JOIN FETCH}: the products and their variants in one statement, one row per variant, which
     * Hibernate folds back into products.
     */
    @Query("select p from ProductEntity p left join fetch p.variants order by p.position")
    List<ProductEntity> findAllWithVariants();

    /** An entity graph says the same without a query: "when you load this, load {@code variants} with it". */
    @EntityGraph(attributePaths = "variants")
    Optional<ProductEntity> findWithVariantsByKey(String key);
}
