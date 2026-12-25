package in.coderarmy.gatekeeper.management.dto.responseDto;

import java.time.Instant;

public record RouteConfigEventDto(
        String changeType,
        String organizationSlug,
        String routeId,
        Long configurationVersion,
        GatewaySyncRouteDto route,
        Instant timestamp
) {}
