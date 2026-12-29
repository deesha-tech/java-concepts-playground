package com.shopcentral.notification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * {@code shopcentral.mail.*}: e-mail. The sandbox rule: against the real Resend API a redirect address
 * is required, and every message goes there instead of to its recipient.
 *
 * <p>{@code @Validated}: Spring Boot checks these constraints while it binds the record, and a broken value stops
 * the start-up with a message that names the property. A wrong setting never reaches the first e-mail.
 *
 * @param adapter     {@code console} (the message is logged; nothing leaves this machine) or {@code resend}
 * @param redirectTo  with the real Resend API: the one address every message is sent to
 * @param retryBaseMs a failed send is retried three times: after this pause, then 4 and 16 times as long
 */
@ConfigurationProperties("shopcentral.mail")
@Validated
public record MailProperties(
        @NotNull(message = "must be console or resend")
        @Pattern(regexp = "console|resend", message = "must be console or resend") String adapter,
        @NotNull @Valid Resend resend,
        @NotBlank(message = "must not be empty") String from,
        String redirectTo,
        @Min(value = 0, message = "must be 0 or more") long retryBaseMs,
        @Min(value = 100, message = "must be at least 100") long timeoutMs) {

    public static final String RESEND = "resend";
    public static final String RESEND_API = "https://api.resend.com";

    /** The Resend account. The key comes from the environment ({@code RESEND_API_KEY}), never from a file. */
    public record Resend(String apiKey, String baseUrl) {

        @Override
        public String toString() {
            return "Resend[apiKey=****, baseUrl=" + baseUrl + "]";
        }
    }

    public boolean isResend() {
        return RESEND.equals(adapter);
    }

    public Duration retryBase() {
        return Duration.ofMillis(retryBaseMs);
    }

    public Duration timeout() {
        return Duration.ofMillis(timeoutMs);
    }

    @AssertTrue(message = "shopcentral.mail.resend.api-key (RESEND_API_KEY) is required with adapter resend")
    public boolean isApiKeyPresent() {
        return !isResend() || (resend != null && resend.apiKey() != null && !resend.apiKey().isBlank());
    }

    @AssertTrue(message = "shopcentral.mail.resend.base-url must be an http or https URL")
    public boolean isBaseUrlUsable() {
        return !isResend() || (resend != null && resend.baseUrl() != null
                && resend.baseUrl().matches("https?://[^\\s]+"));
    }

    @AssertTrue(message = "shopcentral.mail.redirect-to is required when mail goes to the real Resend API, for"
            + " example delivered@resend.dev")
    public boolean isRedirectedWhenReal() {
        return !isResend() || resend == null || resend.baseUrl() == null
                || !resend.baseUrl().startsWith(RESEND_API) || (redirectTo != null && !redirectTo.isBlank());
    }
}
