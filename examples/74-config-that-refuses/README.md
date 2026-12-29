# Ep 74 · The config that refuses to start

## What the reel showed

Someone switches e-mail to the real Resend API and forgets the sandbox redirect. Without a check, the first
order confirmation goes to a real customer from a test machine. ShopCentral's mail settings are a
`@ConfigurationProperties("shopcentral.mail")` record with `@Validated`, so Spring Boot checks them while it
binds them, before any bean uses them:

- `@Pattern`: the adapter is `console` or `resend`, nothing else;
- `@NotBlank`: there is a sender address;
- `@Min(100)`: the timeout is at least 100 ms;
- `@AssertTrue` methods for the rules that span fields: `resend` needs an API key, a usable base URL, and, when
  it points at the real `https://api.resend.com`, a `redirect-to` address (`isRedirectedWhenReal`).

A broken setting stops the start-up with a message that names the property and says how to fix it.

## Run it

```bash
./demo.sh
```

In Codespaces this runs once when the terminal opens. It runs the test, starts the application with the
defaults, then starts it with the adapter set to `resend` and an API key but no redirect address.

To see only the refused start-up:

```bash
./mvnw -q spring-boot:run -Dspring-boot.run.arguments="--shopcentral.mail.adapter=resend --shopcentral.mail.resend.api-key=re_123"
```

Add `--shopcentral.mail.redirect-to=delivered@resend.dev` to the arguments and it starts.

## What you'll see

```
== 1. The test: one context per setting, each refused for a reason
resend + api key, no redirect-to: refused
    redirectedWhenReal: shopcentral.mail.redirect-to is required when mail goes to the real Resend API, for example delivered@resend.dev
resend without an api key: refused
    apiKeyPresent: shopcentral.mail.resend.api-key (RESEND_API_KEY) is required with adapter resend
    redirectedWhenReal: shopcentral.mail.redirect-to is required when mail goes to the real Resend API, for example delivered@resend.dev
adapter=smtp: refused
    adapter: must be console or resend

== 2. Start with the defaults (adapter=console)
Started. Mail settings: MailProperties[adapter=console, resend=Resend[apiKey=****, baseUrl=https://api.resend.com], ...]

== 3. Start against the real Resend API with a key but no redirect address
APPLICATION FAILED TO START
...
    Property: shopcentral.mail.redirectedWhenReal
    Value: "false"
    Reason: shopcentral.mail.redirect-to is required when mail goes to the real Resend API, for example delivered@resend.dev
```

The test (`src/test/java/com/shopcentral/notification/MailPropertiesTest.java`) uses Spring Boot's
`ApplicationContextRunner`: each case starts a tiny context with only the properties record, fed by the real
`application.properties`, and asserts that it started or why it failed. No server, nothing sent.

## Where it comes from

ShopCentral, Spring Boot REST API (DTA-07), session **RA-01 · REST controllers and resource design**: the
monolith's `notification/MailProperties.java` and `ConfigurationPropertiesTest` (the record and its test first
appear in Spring Core & MVC, SC-02). `MailProperties` is copied unchanged, and the Resend cases of the test are
the course's. Simplified here: the course's test checks nine property records at once; this one has only the
mail record, and the application does nothing but bind it and print it.
