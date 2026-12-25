package in.coderarmy.gatekeeper.analytics;

import in.coderarmy.gatekeeper.analytics.document.GatewayAccessLogDocument;
import in.coderarmy.gatekeeper.analytics.dto.responseDto.AnalyticsSummaryDto;
import in.coderarmy.gatekeeper.analytics.repository.GatewayAccessLogRepository;
import in.coderarmy.gatekeeper.analytics.service.AccessEventConsumer;
import in.coderarmy.gatekeeper.analytics.service.AnalyticsQueryService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AnalyticsServiceUnitTest {

    @Test
    void computesSummaryMetricsAndP95Latency() {
        GatewayAccessLogRepository repo = mock(GatewayAccessLogRepository.class);
        AnalyticsQueryService queryService = new AnalyticsQueryService(repo);

        GatewayAccessLogDocument d1 = logDoc("acme", "payments", 200, 20, false, false);
        GatewayAccessLogDocument d2 = logDoc("acme", "payments", 500, 100, false, false);
        GatewayAccessLogDocument d3 = logDoc("acme", "orders", 429, 10, true, false);
        GatewayAccessLogDocument d4 = logDoc("acme", "payments", 201, 40, false, true);

        when(repo.findAllByOrgSlugAndTimestampAfter(eq("acme"), any(Instant.class)))
                .thenReturn(List.of(d1, d2, d3, d4));

        AnalyticsSummaryDto summary = queryService.getSummary("acme", 24);
        assertEquals(4, summary.totalRequests());
        assertEquals(2, summary.errorCount());
        assertEquals(50.0, summary.errorRatePercent());
        assertEquals(1, summary.rateLimitedCount());
        assertEquals(1, summary.idempotentReplays());
        assertEquals(42.5, summary.averageLatencyMs());
        assertEquals(100, summary.p95LatencyMs());
        assertEquals("payments", summary.topRoutes().get(0).routeId());
    }

    @Test
    void consumerPersistsAccessEventToMongo() {
        GatewayAccessLogRepository repo = mock(GatewayAccessLogRepository.class);
        AccessEventConsumer consumer = new AccessEventConsumer(repo, new ObjectMapper());

        String payload = """
                {
                  "orgSlug": "acme",
                  "routeId": "payments",
                  "method": "POST",
                  "path": "/payments",
                  "statusCode": 201,
                  "latencyMs": 32,
                  "rateLimited": false,
                  "idempotentReplay": false,
                  "clientIp": "127.0.0.1",
                  "correlationId": "corr-1",
                  "timestamp": "2026-12-20T12:00:00Z"
                }
                """;

        consumer.consume(payload);
        verify(repo).save(argThat(doc ->
                "acme".equals(doc.getOrgSlug())
                        && "payments".equals(doc.getRouteId())
                        && doc.getStatusCode() == 201
                        && doc.getLatencyMs() == 32));
    }

    private GatewayAccessLogDocument logDoc(
            String orgSlug, String routeId, int status, long latency, boolean rateLimited, boolean replay) {
        GatewayAccessLogDocument doc = new GatewayAccessLogDocument();
        doc.setOrgSlug(orgSlug);
        doc.setRouteId(routeId);
        doc.setStatusCode(status);
        doc.setLatencyMs(latency);
        doc.setRateLimited(rateLimited);
        doc.setIdempotentReplay(replay);
        doc.setTimestamp(Instant.now());
        return doc;
    }
}
