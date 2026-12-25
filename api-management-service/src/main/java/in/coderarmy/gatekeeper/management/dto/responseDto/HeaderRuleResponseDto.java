package in.coderarmy.gatekeeper.management.dto.responseDto;

public record HeaderRuleResponseDto(
        Long id,
        String direction,
        String action,
        String headerName,
        String headerValue
) {}
