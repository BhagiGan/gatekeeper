package in.coderarmy.gatekeeper.analytics.dto.responseDto;

public record RouteMetricDto(
        String routeId,
        long requests,
        long errorCount,
        double averageLatencyMs
) {}
