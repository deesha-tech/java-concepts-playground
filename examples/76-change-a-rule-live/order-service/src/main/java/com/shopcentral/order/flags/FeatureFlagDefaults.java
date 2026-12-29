package com.shopcentral.order.flags;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * The feature flags' defaults as the configuration says <em>now</em>, for a bean that is created again after
 * {@code POST /actuator/refresh} ({@code @RefreshScope}).
 *
 * <p>Why not simply inject {@link FeatureFlagProperties}: it is a record, bound once through its constructor when
 * the application starts. A refresh rebinds a {@code @ConfigurationProperties} bean with setters; an immutable one
 * keeps the values it was built with. So the refreshed bean binds the prefix again from the {@link Environment},
 * which the refresh has just reloaded from the config server.
 *
 * <p>The start-up check cannot stop a running service, so a refreshed value is validated here with the same
 * constraints, and a wrong one is refused: the defaults stay those the service started with, and the log says
 * which value was wrong. A typo in the config repository must not turn every cart request into a {@code 500}.
 */
public final class FeatureFlagDefaults {

    private static final Logger LOG = LoggerFactory.getLogger(FeatureFlagDefaults.class);
    private static final String PREFIX = "shopcentral.feature-flags";

    private FeatureFlagDefaults() {
    }

    public static FeatureFlagProperties current(Environment environment, Validator validator,
                                                FeatureFlagProperties atStart) {
        FeatureFlagProperties now;
        try {
            now = Binder.get(environment).bind(PREFIX, Bindable.of(FeatureFlagProperties.class)).orElse(atStart);
        } catch (RuntimeException e) {
            LOG.error("The feature flags' configuration cannot be read ({}); the defaults stay as at start",
                    e.getMessage());
            return atStart;
        }
        Set<ConstraintViolation<FeatureFlagProperties>> violations = validator.validate(now);
        if (!violations.isEmpty()) {
            LOG.error("The feature flags' configuration is not valid ({}); the defaults stay as at start",
                    violations.stream().map(v -> PREFIX + "." + v.getPropertyPath() + " " + v.getMessage())
                            .sorted().collect(Collectors.joining(", ")));
            return atStart;
        }
        return now;
    }
}
