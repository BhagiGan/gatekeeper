package in.coderarmy.gatekeeper.analytics.service;

import in.coderarmy.gatekeeper.analytics.document.GatewayAccessLogDocument;
import in.coderarmy.gatekeeper.analytics.dto.responseDto.AnalyticsSummaryDto;
import in.coderarmy.gatekeeper.analytics.dto.responseDto.RouteMetricDto;
import in.coderarmy.gatekeeper.analytics.repository.GatewayAccessLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsQueryService {

    private final GatewayAccessLogRepository repository;

    public AnalyticsSummaryDto getSummary(String orgSlug, int hours) {
        int clampedHours = Math.min(168, Math.max(1, hours));
        Instant since = Instant.now().minus(clampedHours, ChronoUnit.HOURS);
        List<GatewayAccessLogDocument> logs = repository.findAllByOrgSlugAndTimestampAfter(orgSlug.toLowerCase(), since);

        long total = logs.size();
        if (total == 0) {
            return new AnalyticsSummaryDto(orgSlug.toLowerCase(), clampedHours, 0, 0, 0.0, 0, 0, 0.0, 0, List.of());
        }

        long errorCount = logs.stream().filter(l -> l.getStatusCode() >= 400).count();
        long rateLimitedCount = logs.stream().filter(GatewayAccessLogDocument::isRateLimited).count();
        long idempotentReplays = logs.stream().filter(GatewayAccessLogDocument::isIdempotentReplay).count();
        double avgLatency = logs.stream().mapToLong(GatewayAccessLogDocument::getLatencyMs).average().orElse(0.0);

        List<Long> sortedLatencies = logs.stream()
                .map(GatewayAccessLogDocument::getLatencyMs)
                .sorted()
                .toList();
        int p95Index = Math.min(sortedLatencies.size() - 1, (int) Math.ceil(0.95 * sortedLatencies.size()) - 1);
        long p95Latency = sortedLatencies.get(Math.max(0, p95Index));

        Map<String, List<GatewayAccessLogDocument>> byRoute = logs.stream()
                .collect(Collectors.groupingBy(GatewayAccessLogDocument::getRouteId));

        List<RouteMetricDto> topRoutes = byRoute.entrySet().stream()
                .map(entry -> {
                    List<GatewayAccessLogDocument> routeLogs = entry.getValue();
                    long routeErrors = routeLogs.stream().filter(l -> l.getStatusCode() >= 400).count();
                    double routeAvg = routeLogs.stream().mapToLong(GatewayAccessLogDocument::getLatencyMs).average().orElse(0.0);
                    return new RouteMetricDto(entry.getKey(), routeLogs.size(), routeErrors, Math.round(routeAvg * 100.0) / 100.0);
                })
                .sorted(Comparator.comparingLong(RouteMetricDto::requests).reversed())
                .limit(10)
                .toList();

        double errorRate = Math.round(((errorCount * 100.0) / total) * 100.0) / 100.0;
        double roundedAvg = Math.round(avgLatency * 100.0) / 100.0;

        return new AnalyticsSummaryDto(
                orgSlug.toLowerCase(),
                clampedHours,
                total,
                errorCount,
                errorRate,
                rateLimitedCount,
                idempotentReplays,
                roundedAvg,
                p95Latency,
                topRoutes
        );
    }

    public Page<GatewayAccessLogDocument> getLogs(String orgSlug, String routeId, int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        String normalizedOrg = orgSlug.toLowerCase();
        if (routeId != null && !routeId.isBlank()) {
            return repository.findAllByOrgSlugAndRouteIdOrderByTimestampDesc(normalizedOrg, routeId.trim(), pageRequest);
        }
        return repository.findAllByOrgSlugOrderByTimestampDesc(normalizedOrg, pageRequest);
    }
}
