package com.shopcentral.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

/**
 * The product aggregate's root, cut down to what the N+1 needs: a key, a position and its variants.
 *
 * <p>{@code variants} is a {@code @OneToMany}, and every {@code @OneToMany} is lazy: loading a product reads one
 * row, and its variants cost a query of their own the first time somebody touches the list.
 */
@Entity
@Table(name = "product")
public class ProductEntity {

    @Id
    @Column(name = "product_key")
    private String key;

    private int position;

    @Enumerated(EnumType.STRING)
    private ProductStatus status;

    @OneToMany(mappedBy = "product")
    @OrderBy("position")
    private List<VariantEntity> variants = new ArrayList<>();

    protected ProductEntity() {
    }

    public String key() {
        return key;
    }

    public List<VariantEntity> variants() {
        return variants;
    }
}
