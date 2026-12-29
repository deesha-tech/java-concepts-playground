package com.shopcentral.catalog;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One variant of a product. The variant holds the foreign key ({@code product_key}). */
@Entity
@Table(name = "variant")
public class VariantEntity {

    @Id
    private String sku;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_key")
    private ProductEntity product;

    private int position;

    protected VariantEntity() {
    }

    public String sku() {
        return sku;
    }
}
