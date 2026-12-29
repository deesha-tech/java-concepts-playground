package com.shopcentral.order.flags;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The feature flags in force. In ShopCentral an operator's saved change (in the database) wins over these
 * defaults; this example has only the defaults.
 */
public class FeatureFlagService {

    private final FeatureFlagProperties defaults;

    public FeatureFlagService(FeatureFlagProperties defaults) {
        this.defaults = defaults;
    }

    public int maxQuantityPerLine() {
        return defaults.maxQuantityPerLine();
    }

    /** The document {@code GET /api/config/feature-flags} serves. */
    public Map<String, Object> document() {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("subscriptionsEnabled", defaults.subscriptionsEnabled());
        value.put("maxQuantityPerLine", defaults.maxQuantityPerLine());
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("container", "shopcentral-config");
        document.put("key", "feature-flags");
        document.put("value", value);
        document.put("persisted", false);
        return document;
    }
}
