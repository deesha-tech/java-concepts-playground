package com.shopcentral.order.flags;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class FeatureFlagsController {

    private final FeatureFlagService flags;

    /** {@code flags} is the refresh-scope proxy: each call reaches the bean as it is since the last refresh. */
    public FeatureFlagsController(FeatureFlagService flags) {
        this.flags = flags;
    }

    @GetMapping("/api/config/feature-flags")
    public Map<String, Object> featureFlags() {
        return flags.document();
    }
}
