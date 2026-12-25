package in.coderarmy.gatekeeper.management.dto.responseDto;

import java.time.Instant;

public record RouteVersionResponseDto(
        Long id,
        Long organizationId,
        String routeId,
        Long versionNumber,
        String changeType,
        String configurationSnapshot,
        Instant createdAt
) {}
