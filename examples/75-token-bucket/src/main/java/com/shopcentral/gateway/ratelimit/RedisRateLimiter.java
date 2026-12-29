package com.shopcentral.gateway.ratelimit;

import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanIterator;
import io.lettuce.core.ScriptOutputType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.RedisAsyncCommands;
import io.lettuce.core.api.sync.RedisCommands;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * A token bucket per client, in Redis ({@code ratelimit/token-bucket.lua}). Redis, not the gateway's memory, so
 * that every instance of the gateway counts against the same bucket: two instances behind a load balancer with a
 * bucket each would let a client through at twice the rate.
 *
 * <p>The course's gateway calls the same script through Spring Data Redis; here it is Lettuce directly.
 */
public final class RedisRateLimiter {

    /** The answer for one request. */
    public record Decision(boolean allowed, long remaining, Duration retryAfter) {

        /** The {@code Retry-After} header the gateway sends with a 429: whole seconds, at least 1. */
        public long retryAfterSeconds() {
            return Math.max(1, (retryAfter.toMillis() + 999) / 1000);
        }
    }

    private final RedisCommands<String, String> redis;
    private final RedisAsyncCommands<String, String> async;
    private final int replenishRate;
    private final int burstCapacity;
    private final String keyPrefix;
    private final String scriptSha;

    public RedisRateLimiter(StatefulRedisConnection<String, String> connection, int replenishRate,
                            int burstCapacity, String keyPrefix) {
        this.redis = connection.sync();
        this.async = connection.async();
        this.replenishRate = replenishRate;
        this.burstCapacity = burstCapacity;
        this.keyPrefix = keyPrefix;
        // SCRIPT LOAD once; every request is then EVALSHA: one round trip, run by Redis as one command.
        this.scriptSha = redis.scriptLoad(read("/ratelimit/token-bucket.lua"));
    }

    /** Takes one token from {@code client}'s bucket, if there is one. */
    public Decision tryTake(String client) {
        List<Long> answer = redis.evalsha(scriptSha, ScriptOutputType.MULTI, new String[] {keyPrefix + client},
                Integer.toString(replenishRate), Integer.toString(burstCapacity), "1");
        if (answer == null || answer.size() != 3) {
            throw new IllegalStateException("unexpected answer from the token bucket script: " + answer);
        }
        return new Decision(answer.get(0) == 1L, answer.get(1), Duration.ofMillis(answer.get(2)));
    }

    /**
     * The same, without waiting for the answer: a page that fires many requests at once. Lettuce sends each
     * command as soon as it is called, so a loop of these reaches Redis together.
     */
    public CompletableFuture<Decision> tryTakeAsync(String client) {
        return async.evalsha(scriptSha, ScriptOutputType.MULTI, new String[] {keyPrefix + client},
                        Integer.toString(replenishRate), Integer.toString(burstCapacity), "1")
                .toCompletableFuture()
                .thenApply(answer -> {
                    List<?> values = (List<?>) answer;
                    return new Decision((Long) values.get(0) == 1L, (Long) values.get(1),
                            Duration.ofMillis((Long) values.get(2)));
                });
    }

    /** Every bucket of this prefix removed, so the demo starts with full buckets. */
    public void reset() {
        List<String> keys = new ArrayList<>(keys());
        if (!keys.isEmpty()) {
            redis.del(keys.toArray(String[]::new));
        }
    }

    /** The buckets in Redis now. */
    public List<String> keys() {
        List<String> keys = new ArrayList<>();
        ScanIterator.scan(redis, ScanArgs.Builder.matches(keyPrefix + "*").limit(500)).forEachRemaining(keys::add);
        keys.sort(null);
        return keys;
    }

    private static String read(String resource) {
        try (InputStream in = RedisRateLimiter.class.getResourceAsStream(resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
