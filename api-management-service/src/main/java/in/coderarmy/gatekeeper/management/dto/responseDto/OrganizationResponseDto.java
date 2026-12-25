package in.coderarmy.gatekeeper.management.dto.responseDto;

import java.time.Instant;

public record OrganizationResponseDto(
        Long id,
        String name,
        String slug,
        String status,
        Instant createdAt,
        Instant updatedAt
) {}
