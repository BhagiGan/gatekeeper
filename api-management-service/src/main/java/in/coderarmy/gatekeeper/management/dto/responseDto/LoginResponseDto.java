package in.coderarmy.gatekeeper.management.dto.responseDto;

import java.util.List;

public record LoginResponseDto(
        String token,
        String username,
        String role,
        Long organizationId,
        List<String> authorities,
        long expiresInSeconds
) {}
