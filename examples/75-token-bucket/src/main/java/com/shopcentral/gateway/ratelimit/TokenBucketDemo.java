package com.shopcentral.gateway.ratelimit;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The gateway's rate limit with the gateway's settings: 20 requests a second sustained, bursts of 40, one bucket
 * per client, kept in Redis.
 */
public final class TokenBucketDemo {

    /** config-repo/api-gateway.properties: shopcentral.gateway.rate-limit.replenish-rate=20 */
    static final int REPLENISH_RATE = 20;
    /** config-repo/api-gateway.properties: shopcentral.gateway.rate-limit.burst-capacity=40 */
    static final int BURST_CAPACITY = 40;
    /** config-repo/api-gateway.properties: shopcentral.gateway.rate-limit.key-prefix=rate-limit: */
    static final String KEY_PREFIX = "rate-limit:";

    public static void main(String[] args) throws Exception {
        String host = System.getenv().getOrDefault("REDIS_HOST", "localhost");
        RedisClient client = RedisClient.create("redis://" + host + ":6379");
        try (StatefulRedisConnection<String, String> connection = client.connect()) {
            RedisRateLimiter limiter = new RedisRateLimiter(connection, REPLENISH_RATE, BURST_CAPACITY,
                    KEY_PREFIX);
            // Warm up the connection and the JIT on a throwaway bucket, so the burst below is as fast as a real one.
            for (int i = 0; i < 300; i++) {
                limiter.tryTake("warm-up");
            }
            limiter.reset();
            System.out.printf("Token bucket in Redis at %s: %d tokens a second, bursts of %d%n%n", host,
                    REPLENISH_RATE, BURST_CAPACITY);

            String asha = ClientKey.of("asha-session-cookie", "10.0.0.7");

            // 1. A burst: 45 requests at once from one shopper.
            System.out.println("1. Asha's page fires 45 requests at once");
            burst(limiter, asha, 45);

            // 2. Refill: half a second later, 20 a second has put about 10 tokens back.
            Thread.sleep(500);
            System.out.println();
            System.out.println("2. Half a second later she sends 15 more (20 a second refills about 10 tokens)");
            burst(limiter, asha, 15);

            // 3. Separate buckets: Asha's empty bucket is hers alone.
            System.out.println();
            System.out.println("3. Other clients have buckets of their own");
            RedisRateLimiter.Decision ravi = limiter.tryTake(ClientKey.of("ravi-session-cookie", "10.0.0.8"));
            RedisRateLimiter.Decision visitor = limiter.tryTake(ClientKey.of(null, "10.0.0.9"));
            System.out.printf("   Ravi (another session)     : %s, %d tokens left%n", status(ravi), ravi.remaining());
            System.out.printf("   a visitor without a session: %s, %d tokens left (counted by address)%n",
                    status(visitor), visitor.remaining());
            System.out.println("   the buckets in Redis (cookies hashed, never stored):");
            limiter.keys().forEach(key -> System.out.println("     " + key));

            // 4. Many threads at once: the script runs as one command, so nobody gets the last token twice.
            System.out.println();
            System.out.println("4. Priya: 100 requests from 16 threads at the same moment");
            String priya = ClientKey.of("priya-session-cookie", "10.0.0.10");
            ExecutorService pool = Executors.newFixedThreadPool(16);
            try {
                List<Callable<Boolean>> requests = new ArrayList<>();
                for (int i = 0; i < 100; i++) {
                    requests.add(() -> limiter.tryTake(priya).allowed());
                }
                int allowed = 0;
                for (Future<Boolean> answer : pool.invokeAll(requests)) {
                    allowed += answer.get() ? 1 : 0;
                }
                System.out.printf("   allowed %d, refused %d (the bucket holds %d; one more if 50 ms passed)%n",
                        allowed, 100 - allowed, BURST_CAPACITY);
            } finally {
                pool.shutdownNow();
            }
        } finally {
            client.shutdown();
        }
    }

    /** Sends {@code count} requests at once (without waiting between them) and prints runs of the same answer. */
    private static void burst(RedisRateLimiter limiter, String clientKey, int count) {
        List<CompletableFuture<RedisRateLimiter.Decision>> sent = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            sent.add(limiter.tryTakeAsync(clientKey));
        }
        List<RedisRateLimiter.Decision> decisions = sent.stream().map(CompletableFuture::join).toList();
        int from = 0;
        for (int i = 1; i <= count; i++) {
            if (i == count || decisions.get(i).allowed() != decisions.get(from).allowed()) {
                RedisRateLimiter.Decision first = decisions.get(from);
                RedisRateLimiter.Decision last = decisions.get(i - 1);
                String range = from + 1 == i ? "request " + i : "requests " + (from + 1) + "-" + i;
                if (first.allowed()) {
                    System.out.printf("   %-15s 200, tokens left %d down to %d%n", range, first.remaining(),
                            last.remaining());
                } else {
                    System.out.printf("   %-15s 429 rate-limited, Retry-After: %d (the script says %d ms)%n", range,
                            first.retryAfterSeconds(), first.retryAfter().toMillis());
                }
                from = i;
            }
        }
    }

    private static String status(RedisRateLimiter.Decision decision) {
        return decision.allowed() ? "200" : "429";
    }
}
