package in.coderarmy.gatekeeper.management.service;

import in.coderarmy.gatekeeper.management.dto.responseDto.RouteConfigEventDto;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
@Slf4j
public class RouteConfigEventPublisher {

    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectMapper objectMapper;
    private final String topic;

    public RouteConfigEventPublisher(
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            ObjectMapper objectMapper,
            @Value("${gatekeeper.kafka.route-config-topic}") String topic
    ) {
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.objectMapper = objectMapper;
        this.topic = topic;
    }

    public void publish(RouteConfigEventDto event) {
        KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            log.debug("KafkaTemplate unavailable; skipping route config event {}", event.routeId());
            return;
        }
        try {
            String key = event.organizationSlug() + ":" + event.routeId();
            String payload = objectMapper.writeValueAsString(event);
            kafkaTemplate.send(topic, key, payload);
        } catch (Exception ex) {
            log.warn("Unable to publish route config event to Kafka topic {}: {}", topic, ex.getMessage());
        }
    }
}
