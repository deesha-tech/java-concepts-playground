# Ep 75 · 45 requests at once. The gateway lets 40 through

## What the reel showed

ShopCentral's API gateway gives every client a **token bucket**: it holds at most 40 tokens (the burst) and
refills at 20 tokens a second. Each request takes a token; an empty bucket means `429 rate-limited` with a
`Retry-After` header, and the request never reaches the service. The bucket lives in **Redis**, not in the
gateway's memory, so two gateway instances count against the same bucket. And the whole check (read the bucket,
refill it for the time that passed, take a token, write it back) is one **Lua script**, which Redis runs as a
single command, so two requests at the same moment can never both take the last token.

This example runs the course's real script, `src/main/resources/ratelimit/token-bucket.lua`, unchanged, against
a real Redis, with the gateway's real settings (`replenish-rate=20`, `burst-capacity=40`).

## Run it

```bash
./mvnw -q compile exec:java
```

In Codespaces, Redis starts next to your container and this runs once when the terminal opens. On your own
machine, start a Redis first, for example `docker run --rm -p 6379:6379 redis:7.4-alpine`
(set `REDIS_HOST` if it is not on `localhost`).

## What you'll see

The milliseconds vary a little.

```
1. Asha's page fires 45 requests at once
   requests 1-40   200, tokens left 39 down to 0
   requests 41-45  429 rate-limited, Retry-After: 1 (the script says 49 ms)

2. Half a second later she sends 15 more (20 a second refills about 10 tokens)
   requests 1-10   200, tokens left 9 down to 0
   requests 11-15  429 rate-limited, Retry-After: 1 (the script says 40 ms)

3. Other clients have buckets of their own
   Ravi (another session)     : 200, 39 tokens left
   a visitor without a session: 200, 39 tokens left (counted by address)
   the buckets in Redis (cookies hashed, never stored):
     rate-limit:address:10.0.0.9
     rate-limit:session:3b9847ae747f0b2b3229ec88e5de7c27
     rate-limit:session:b6fe3f854a6fb989503e8524b6d85e08

4. Priya: 100 requests from 16 threads at the same moment
   allowed 40, refused 60 (the bucket holds 40; one more if 50 ms passed)
```

The script answers "wait 49 ms" (one token at 20 a second takes 50 ms); the gateway rounds that up to whole
seconds for the `Retry-After` header, never less than 1.

## Where it comes from

ShopCentral, Microservices with Spring Cloud (DTA-09), session **MS-05 · API gateway with Spring Cloud
Gateway**, Lab 4 (rate limiting with Redis). The Lua script and the settings are the course's; `RedisRateLimiter`
and `ClientKey` follow the gateway's classes of the same names. Simplified here: there is no gateway. The course
runs the limiter as a filter in front of eight services, answers with a problem detail, fails open when Redis is
down, and leaves payment webhooks uncounted; this example calls the script from a plain Java `main` through
Lettuce (the Redis client Spring Data Redis uses) and prints the decisions instead of sending HTTP responses.
