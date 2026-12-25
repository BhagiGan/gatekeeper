package in.coderarmy.gatekeeper.gateway.model;

import java.time.Instant;

public record RouteConfigEvent(
        String changeType,
        String organizationSlug,
        String routeId,
        Long configurationVersion,
        GatewayRouteDefinition route,
        Instant timestamp
) {}
