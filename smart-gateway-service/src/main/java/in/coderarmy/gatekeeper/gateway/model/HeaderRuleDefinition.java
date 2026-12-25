package in.coderarmy.gatekeeper.gateway.model;

public record HeaderRuleDefinition(
        Long id,
        String direction,
        String action,
        String headerName,
        String headerValue
) {}
