package com.shopcentral.notification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Each case starts a context that holds nothing but the properties record, fed by the real
 * {@code application.properties} ({@link ConfigDataApplicationContextInitializer} loads it the way
 * {@code SpringApplication} does). No server, nothing sent.
 */
class MailPropertiesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MailProperties.class)
    static class Settings {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Settings.class);

    @Test
    void theDefaultsStartAndLogMailToTheConsole() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(MailProperties.class).adapter()).isEqualTo("console");
        });
    }

    @Test
    void theRealResendApiIsOnlyAllowedWithARedirectAddress() {
        runner.withPropertyValues("shopcentral.mail.adapter=resend", "shopcentral.mail.resend.api-key=re_123")
                .run(context -> {
                    print("resend + api key, no redirect-to", context.getStartupFailure());
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessageContaining("shopcentral.mail.redirect-to");
                });
        runner.withPropertyValues("shopcentral.mail.adapter=resend", "shopcentral.mail.resend.api-key=re_123",
                "shopcentral.mail.redirect-to=delivered@resend.dev").run(context ->
                assertThat(context.getBean(MailProperties.class).redirectTo()).isEqualTo("delivered@resend.dev"));
        // Against WireMock no redirect is needed: nothing leaves the machine.
        runner.withPropertyValues("shopcentral.mail.adapter=resend", "shopcentral.mail.resend.api-key=re_123",
                "shopcentral.mail.resend.base-url=http://localhost:8089").run(context ->
                assertThat(context.getBean(MailProperties.class).isResend()).isTrue());
        runner.withPropertyValues("shopcentral.mail.adapter=resend").run(context -> {
            print("resend without an api key", context.getStartupFailure());
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("RESEND_API_KEY");
        });
        runner.withPropertyValues("shopcentral.mail.adapter=smtp").run(context -> {
            print("adapter=smtp", context.getStartupFailure());
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("must be console or resend");
        });
    }

    @Test
    void aTimeoutBelow100msAndAnEmptySenderAreRefusedToo() {
        runner.withPropertyValues("shopcentral.mail.timeout-ms=50").run(context ->
                assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("must be at least 100"));
        runner.withPropertyValues("shopcentral.mail.from=").run(context ->
                assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("must not be empty"));
    }

    /** Prints each refused field and its message, the lines Spring Boot puts in its start-up failure. */
    private static void print(String setting, Throwable failure) {
        Throwable root = failure;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        System.out.println(setting + ": refused");
        root.getMessage().lines().filter(line -> line.contains("Field error")).forEach(line -> {
            Matcher field = FIELD.matcher(line);
            Matcher message = MESSAGE.matcher(line);
            String reason = null;
            while (message.find()) {
                reason = message.group(1);             // the last default message is the constraint's
            }
            System.out.println("    " + (field.find() ? field.group(1) : "?") + ": " + reason);
        });
    }

    private static final Pattern FIELD = Pattern.compile("on field '([^']+)'");
    private static final Pattern MESSAGE = Pattern.compile("default message \\[([^\\]]*)\\]");
}
