package com.shopcentral.order.flags;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * {@code shopcentral.feature-flags.*}: the feature flags an environment starts with, typed and validated at
 * start-up.
 *
 * @param maxQuantityPerLine how many units one cart line may hold
 */
@ConfigurationProperties("shopcentral.feature-flags")
@Validated
public record FeatureFlagProperties(
        boolean subscriptionsEnabled,
        @Min(value = 1, message = "must be 1 to 99") @Max(value = 99, message = "must be 1 to 99")
        int maxQuantityPerLine) {
}
