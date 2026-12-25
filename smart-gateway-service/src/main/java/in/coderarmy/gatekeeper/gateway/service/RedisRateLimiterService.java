package in.coderarmy.gatekeeper.gateway.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
@Slf4j
public class RedisRateLimiterService {

    private static final DefaultRedisScript<List> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('INCR', KEYS[1])\n" +
            "if tonumber(current) == 1 then\n" +
            "  redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))\n" +
            "end\n" +
            "local ttl = redis.call('TTL', KEYS[1])\n" +
            "return {current, ttl}",
            List.class
    );

    private final StringRedisTemplate redisTemplate;

    public RedisRateLimiterService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public RateLimitDecision checkLimit(String orgSlug, String routeId, String clientIp, Integer requestsPerMinute) {
        if (requestsPerMinute == null || requestsPerMinute <= 0) {
            return new RateLimitDecision(true, -1, -1, 0);
        }

        long epochMinute = Instant.now().getEpochSecond() / 60L;
        String key = "gk:rl:" + orgSlug + ":" + routeId + ":" + clientIp + ":" + epochMinute;

        try {
            @SuppressWarnings("unchecked")
            List<Object> result = redisTemplate.execute(
                    RATE_LIMIT_SCRIPT,
                    List.of(key),
                    "65"
            );
            if (result == null || result.size() < 2) {
                return new RateLimitDecision(true, requestsPerMinute, requestsPerMinute, 0);
            }
            long current = ((Number) result.get(0)).longValue();
            long ttl = Math.max(1L, ((Number) result.get(1)).longValue());
            boolean allowed = current <= requestsPerMinute;
            long remaining = Math.max(0L, requestsPerMinute - current);
            return new RateLimitDecision(allowed, requestsPerMinute, remaining, allowed ? 0L : ttl);
        } catch (Exception ex) {
            log.warn("Redis rate limiter unavailable (failing open): {}", ex.getMessage());
            return new RateLimitDecision(true, requestsPerMinute, requestsPerMinute, 0);
        }
    }

    public record RateLimitDecision(boolean allowed, int limit, long remaining, long retryAfterSeconds) {}
}
