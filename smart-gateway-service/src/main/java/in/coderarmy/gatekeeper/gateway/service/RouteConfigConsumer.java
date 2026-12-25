package in.coderarmy.gatekeeper.gateway.service;

import in.coderarmy.gatekeeper.gateway.model.RouteConfigEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
@Slf4j
public class RouteConfigConsumer {

    private final GatewayRouteRegistry routeRegistry;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${gatekeeper.kafka.route-config-topic:gatekeeper.route-config.events}",
            groupId = "${spring.kafka.consumer.group-id:gatekeeper-gateway}"
    )
    public void onRouteConfigEvent(String payload) {
        try {
            RouteConfigEvent event = objectMapper.readValue(payload, RouteConfigEvent.class);
            routeRegistry.applyConfigEvent(event);
            log.info("Applied route config event {} for {}/{} v{}",
                    event.changeType(), event.organizationSlug(), event.routeId(), event.configurationVersion());
        } catch (Exception ex) {
            log.warn("Failed to process route config event: {}", ex.getMessage());
        }
    }
}
