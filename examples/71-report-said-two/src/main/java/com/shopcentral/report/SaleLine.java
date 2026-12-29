package com.shopcentral.report;

import java.util.Objects;

/** One sold line of a placed order, as a report reads it: two units of Assam tea is ONE line with quantity 2. */
public record SaleLine(String orderNumber, String storeKey, String sku, String categoryKey, int quantity,
                       Money lineTotal) {

    public SaleLine {
        Objects.requireNonNull(orderNumber, "orderNumber");
        Objects.requireNonNull(storeKey, "storeKey");
        Objects.requireNonNull(sku, "sku");
        Objects.requireNonNull(categoryKey, "categoryKey");
        Objects.requireNonNull(lineTotal, "lineTotal");
    }
}
