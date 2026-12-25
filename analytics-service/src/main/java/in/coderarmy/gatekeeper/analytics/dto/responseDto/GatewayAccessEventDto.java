package in.coderarmy.gatekeeper.analytics.dto.responseDto;

import java.time.Instant;

public record GatewayAccessEventDto(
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
