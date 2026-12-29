-- MS-05 Lab 4 · one token bucket per client, kept in Redis and changed in one step.
--
-- The same algorithm as Spring Cloud Gateway's RedisRateLimiter (request_rate_limiter.lua, server WebFlux):
-- a bucket holds at most `capacity` tokens and refills at `rate` tokens per second; a request takes `requested`
-- tokens or is refused. A Lua script runs in Redis as one command, so two gateway instances (or two threads)
-- that read and write the same bucket at the same moment cannot both take its last token.
--
-- KEYS[1]  the client's bucket: a hash with the tokens left and the instant (ms) they were counted
-- ARGV[1]  rate, tokens per second
-- ARGV[2]  capacity, the burst a client may send at once
-- ARGV[3]  tokens this request takes
-- returns  { 1 if allowed else 0, whole tokens left, ms until enough tokens for this request (0 if allowed) }
local rate = tonumber(ARGV[1])
local capacity = tonumber(ARGV[2])
local requested = tonumber(ARGV[3])

-- Redis's clock, not the gateway's: every gateway instance counts on the same one.
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)

local bucket = redis.call('HMGET', KEYS[1], 'tokens', 'at')
local tokens = tonumber(bucket[1])
local at = tonumber(bucket[2])
if tokens == nil or at == nil then
  tokens = capacity
  at = now
end

tokens = math.min(capacity, tokens + math.max(0, now - at) * rate / 1000)

local allowed = 0
local wait = 0
if tokens >= requested then
  tokens = tokens - requested
  allowed = 1
else
  wait = math.ceil((requested - tokens) * 1000 / rate)
end

redis.call('HSET', KEYS[1], 'tokens', tostring(tokens), 'at', tostring(now))
-- A full bucket is the same as no bucket: the key goes once it would have refilled, plus a second.
redis.call('PEXPIRE', KEYS[1], math.ceil(capacity * 1000 / rate) + 1000)

return { allowed, math.floor(tokens), wait }
