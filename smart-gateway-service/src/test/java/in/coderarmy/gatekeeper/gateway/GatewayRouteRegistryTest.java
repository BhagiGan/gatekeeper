package in.coderarmy.gatekeeper.gateway;

import in.coderarmy.gatekeeper.gateway.model.GatewayRouteDefinition;
import in.coderarmy.gatekeeper.gateway.model.RouteConfigEvent;
import in.coderarmy.gatekeeper.gateway.service.GatewayRouteRegistry;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GatewayRouteRegistryTest {

    @Test
    void matchesSpecificRouteAndIgnoresStaleVersionEvents() {
        GatewayRouteRegistry registry = new GatewayRouteRegistry();

        GatewayRouteDefinition v2 = new GatewayRouteDefinition(
                1L, 10L, "acme", "orders", "/orders/**",
                "http://localhost:9001", "/api", 100, 3000,
                true, true, 2L, Set.of("GET", "POST"), List.of()
        );
        registry.replaceAll(List.of(v2));

        assertTrue(registry.matchRoute("acme", "/orders/123").isPresent());
        assertEquals("orders", registry.matchRoute("acme", "/orders/123").get().routeId());

        // Stale v1 deactivation event must be ignored
        registry.applyConfigEvent(new RouteConfigEvent("DEACTIVATED", "acme", "orders", 1L, null, Instant.now()));
        assertTrue(registry.matchRoute("acme", "/orders/123").isPresent());

        // Newer v3 deactivation removes route
        registry.applyConfigEvent(new RouteConfigEvent("DEACTIVATED", "acme", "orders", 3L, null, Instant.now()));
        assertTrue(registry.matchRoute("acme", "/orders/123").isEmpty());
    }
}
