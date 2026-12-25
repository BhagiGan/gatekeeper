package in.coderarmy.gatekeeper.analytics.service;

import in.coderarmy.gatekeeper.analytics.document.GatewayAccessLogDocument;
import in.coderarmy.gatekeeper.analytics.dto.responseDto.GatewayAccessEventDto;
import in.coderarmy.gatekeeper.analytics.repository.GatewayAccessLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccessEventConsumer {

    private final GatewayAccessLogRepository repository;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${gatekeeper.kafka.access-events-topic:gatekeeper.access-events}",
            groupId = "${spring.kafka.consumer.group-id:gatekeeper-analytics}"
    )
    public void consume(String payload) {
        try {
            GatewayAccessEventDto event = objectMapper.readValue(payload, GatewayAccessEventDto.class);
            GatewayAccessLogDocument doc = new GatewayAccessLogDocument();
            doc.setOrgSlug(event.orgSlug());
            doc.setRouteId(event.routeId());
            doc.setMethod(event.method());
            doc.setPath(event.path());
            doc.setStatusCode(event.statusCode());
            doc.setLatencyMs(event.latencyMs());
            doc.setRateLimited(event.rateLimited());
            doc.setIdempotentReplay(event.idempotentReplay());
            doc.setClientIp(event.clientIp());
            doc.setCorrelationId(event.correlationId());
            doc.setTimestamp(event.timestamp() != null ? event.timestamp() : Instant.now());
            repository.save(doc);
        } catch (Exception ex) {
            log.warn("Failed to ingest gateway access event: {}", ex.getMessage());
        }
    }
}
