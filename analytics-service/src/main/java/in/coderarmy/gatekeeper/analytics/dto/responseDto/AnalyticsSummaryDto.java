package in.coderarmy.gatekeeper.analytics.dto.responseDto;

import java.util.List;

public record AnalyticsSummaryDto(
        String orgSlug,
        int windowHours,
        long totalRequests,
        long errorCount,
        double errorRatePercent,
        long rateLimitedCount,
        long idempotentReplays,
        double averageLatencyMs,
        long p95LatencyMs,
        List<RouteMetricDto> topRoutes
) {}
