package com.shopcentral.order;

import com.shopcentral.order.flags.FeatureFlagDefaults;
import com.shopcentral.order.flags.FeatureFlagProperties;
import com.shopcentral.order.flags.FeatureFlagService;
import jakarta.validation.Validator;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

@SpringBootApplication
@EnableConfigurationProperties(FeatureFlagProperties.class)
public class OrderServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }

    /**
     * {@code @RefreshScope}: every caller holds a proxy; {@code POST /actuator/refresh} reloads the configuration
     * from the config server and throws the service away, and the next call creates it again with the defaults as
     * they are now ({@link FeatureFlagDefaults}).
     */
    @Bean
    @RefreshScope
    FeatureFlagService featureFlagService(FeatureFlagProperties atStart, Environment environment,
                                          Validator validator) {
        return new FeatureFlagService(FeatureFlagDefaults.current(environment, validator, atStart));
    }
}
