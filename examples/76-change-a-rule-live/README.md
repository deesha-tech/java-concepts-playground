# Ep 76 · Change a rule in the middle of a sale. No restart

## What the reel showed

The business wants a cart line limited to 7 units instead of 10, now, during a sale. ShopCentral's order
service reads `shopcentral.feature-flags.max-quantity-per-line` from a **Spring Cloud Config server**, which
serves it from a **Git repository**. So the change is a commit, not a deployment:

1. commit `max-quantity-per-line=7` to the configuration repository;
2. the running service still says 10: it read its settings when it started;
3. `POST /actuator/refresh` reloads the settings from the config server and answers with the keys that changed;
4. the service now says 7, and 8 units on a cart line are refused with `422 quantity-limit`.

The bean that holds the flags is `@RefreshScope`: a refresh throws it away and the next request builds it again
from the new values. The properties are a record, and a record is bound once through its constructor, so the
refreshed bean binds the prefix again from the environment (`FeatureFlagDefaults`) and validates it, so a typo
in Git cannot break a running service.

## Run it

```bash
./demo.sh
```

In Codespaces this runs once when the terminal opens. The script builds two small Spring Boot applications,
makes a Git repository from `config-repo/` under `target/demo/`, starts the config server on port 8888 and the
order service on port 8083, walks through the four steps with `curl`, and stops both at the end. The logs are in
`target/demo/`.

## What you'll see

```
== Start the config server (8888) on that repository, then the order service (8083)
GET /api/config/feature-flags -> maxQuantityPerLine 10

== Commit max-quantity-per-line=7 to the configuration repository
730e7b9 Max 7 units per line
GET /api/config/feature-flags -> maxQuantityPerLine 10   (the service read its settings at start)

== POST /actuator/refresh on the order service
-> ["config.client.version","shopcentral.feature-flags.max-quantity-per-line"]   (the keys whose value changed)
GET /api/config/feature-flags -> maxQuantityPerLine 7

== The rule is in force: add 8 units of TEA-ASM-250G to a cart line
{"detail":"Max 7 units per line (TEA-ASM-250G has 8).","status":422,"title":"Quantity limit","type":"https://shopcentral.test/problems/quantity-limit","code":"quantity-limit"}
-> HTTP 422
and 7 units:
{"sku":"TEA-ASM-250G","quantity":7}
-> HTTP 201
```

(`config.client.version` is the Git commit the settings came from; it changes with every refresh after a commit.)

## Where it comes from

ShopCentral, Microservices with Spring Cloud (DTA-09), session **MS-03 · Centralised configuration with Spring
Cloud Config**, Lab 4 (refresh at runtime): `ConfigRefreshSystemTest`, `config-repo/order-service.properties`,
and the order service's `FeatureFlagProperties`, `FeatureFlagDefaults` and `@RefreshScope` `FeatureFlagService`.

Simplified here:

- **Refresh is open.** In ShopCentral `POST /actuator/refresh` is an operator route: without a staff token it is
  `401`, and the front door does not pass it through. This example has no security, so anyone who can reach
  port 8083 can refresh. Do not expose it like this.
- The order service has only the flags and one cart rule. There is no cart to create, no database (an
  operator's saved flag change, which would win over these defaults, is left out), and only two flags.
- The config server has only its Git backend (no Vault, no encrypted values).
