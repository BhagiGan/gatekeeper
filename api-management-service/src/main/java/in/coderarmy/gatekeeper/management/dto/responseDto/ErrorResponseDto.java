package in.coderarmy.gatekeeper.management.dto.responseDto;

import java.time.Instant;
import java.util.Map;

public record ErrorResponseDto(
        int status,
        String error,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp
) {}
