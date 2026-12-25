package in.coderarmy.gatekeeper.gateway.service;

import in.coderarmy.gatekeeper.gateway.model.GatewayRouteDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ControlPlaneSyncService {

    private final GatewayRouteRegistry routeRegistry;
    private final RestClient restClient;
    private final String serviceUsername;
    private final String servicePassword;

    public ControlPlaneSyncService(
            GatewayRouteRegistry routeRegistry,
            @Value("${gatekeeper.control-plane.base-url}") String baseUrl,
            @Value("${gatekeeper.control-plane.service-username}") String serviceUsername,
            @Value("${gatekeeper.control-plane.service-password:}") String servicePassword
    ) {
        this.routeRegistry = routeRegistry;
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.serviceUsername = serviceUsername;
        this.servicePassword = servicePassword;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${gatekeeper.control-plane.sync-interval-ms:60000}")
    public void syncRoutes() {
        if (servicePassword == null || servicePassword.isBlank()) {
            log.debug("Skipping control-plane route sync because service-password is not configured");
            return;
        }
        try {
            Map<?, ?> loginRes = restClient.post()
                    .uri("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("username", serviceUsername, "password", servicePassword))
                    .retrieve()
                    .body(Map.class);

            Object tokenObj = loginRes != null ? loginRes.get("token") : null;
            if (tokenObj == null) {
                log.warn("Control plane login returned no JWT token");
                return;
            }

            List<GatewayRouteDefinition> routes = restClient.get()
                    .uri("/api/internal/gateway/routes")
                    .header("Authorization", "Bearer " + tokenObj)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            if (routes != null) {
                routeRegistry.replaceAll(routes);
                log.info("Synced {} active routes from control plane", routes.size());
            }
        } catch (Exception ex) {
            log.warn("Control plane sync skipped/failed: {}", ex.getMessage());
        }
    }
}
