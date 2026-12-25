package in.coderarmy.gatekeeper.gateway.model;

import java.util.List;
import java.util.Set;

public record GatewayRouteDefinition(
        Long id,
        Long organizationId,
        String organizationSlug,
        String routeId,
        String pathPattern,
        String targetBaseUrl,
        String targetPathPrefix,
        Integer requestsPerMinute,
        Integer responseTimeoutMs,
        boolean idempotencyEnabled,
        boolean active,
        Long configurationVersion,
        Set<String> allowedMethods,
        List<HeaderRuleDefinition> headerRules
) {}
