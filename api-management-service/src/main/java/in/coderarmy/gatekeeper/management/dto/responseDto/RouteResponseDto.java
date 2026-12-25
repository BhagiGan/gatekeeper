package in.coderarmy.gatekeeper.management.dto.responseDto;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public record RouteResponseDto(
        Long id,
        Long organizationId,
        String organizationSlug,
        String routeId,
        String name,
        String pathPattern,
        String targetBaseUrl,
        String targetPathPrefix,
        Integer requestsPerMinute,
        Integer responseTimeoutMs,
        boolean idempotencyEnabled,
        boolean active,
        Long configurationVersion,
        Set<String> allowedMethods,
        List<HeaderRuleResponseDto> headerRules,
        Instant createdAt,
        Instant updatedAt
) {}
