package in.coderarmy.gatekeeper.gateway.service;

import in.coderarmy.gatekeeper.gateway.model.CachedIdempotentResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class IdempotencyService {

    private static final Duration IDEMPOTENCY_TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public Optional<CachedIdempotentResponse> findCached(
            String orgSlug, String routeId, String method, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        String key = buildKey(orgSlug, routeId, method, idempotencyKey);
        try {
            String raw = redisTemplate.opsForValue().get(key);
            if (raw == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(raw, CachedIdempotentResponse.class));
        } catch (Exception ex) {
            log.warn("Redis idempotency lookup failed: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public void save(
            String orgSlug, String routeId, String method, String idempotencyKey, CachedIdempotentResponse response) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return;
        }
        String key = buildKey(orgSlug, routeId, method, idempotencyKey);
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(response), IDEMPOTENCY_TTL);
        } catch (Exception ex) {
            log.warn("Redis idempotency store failed: {}", ex.getMessage());
        }
    }

    private String buildKey(String orgSlug, String routeId, String method, String idempotencyKey) {
        return "gk:idem:" + orgSlug + ":" + routeId + ":" + method + ":" + idempotencyKey.trim();
    }
}
