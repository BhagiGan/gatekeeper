package in.coderarmy.gatekeeper.gateway.model;

import java.time.Instant;

public record GatewayAccessEvent(
        String orgSlug,
        String routeId,
        String method,
        String path,
        int statusCode,
        long latencyMs,
        boolean rateLimited,
        boolean idempotentReplay,
        String clientIp,
        String correlationId,
        Instant timestamp
) {}
