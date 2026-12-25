package in.coderarmy.gatekeeper.gateway.service;

import in.coderarmy.gatekeeper.gateway.model.GatewayRouteDefinition;
import in.coderarmy.gatekeeper.gateway.model.RouteConfigEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.AntPathMatcher;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GatewayRouteRegistry {

    private final AntPathMatcher pathMatcher = new AntPathMatcher();
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, GatewayRouteDefinition>> routesByOrg =
            new ConcurrentHashMap<>();

    public void replaceAll(List<GatewayRouteDefinition> definitions) {
        ConcurrentHashMap<String, ConcurrentHashMap<String, GatewayRouteDefinition>> next = new ConcurrentHashMap<>();
        for (GatewayRouteDefinition def : definitions) {
            if (!def.active()) continue;
            next.computeIfAbsent(def.organizationSlug().toLowerCase(), k -> new ConcurrentHashMap<>())
                    .put(def.routeId(), def);
        }
        routesByOrg.clear();
        routesByOrg.putAll(next);
    }

    public void applyConfigEvent(RouteConfigEvent event) {
        if (event == null || event.organizationSlug() == null || event.routeId() == null) return;
        String orgKey = event.organizationSlug().toLowerCase();
        ConcurrentHashMap<String, GatewayRouteDefinition> orgRoutes =
                routesByOrg.computeIfAbsent(orgKey, k -> new ConcurrentHashMap<>());

        GatewayRouteDefinition existing = orgRoutes.get(event.routeId());
        if (existing != null && event.configurationVersion() != null
                && event.configurationVersion() < existing.configurationVersion()) {
            return;
        }

        if ("DELETED".equalsIgnoreCase(event.changeType())
                || "DEACTIVATED".equalsIgnoreCase(event.changeType())
                || event.route() == null
                || !event.route().active()) {
            orgRoutes.remove(event.routeId());
            return;
        }

        orgRoutes.put(event.routeId(), event.route());
    }

    public Optional<GatewayRouteDefinition> matchRoute(String orgSlug, String requestPath) {
        if (orgSlug == null || requestPath == null) return Optional.empty();
        Map<String, GatewayRouteDefinition> orgRoutes = routesByOrg.get(orgSlug.toLowerCase());
        if (orgRoutes == null || orgRoutes.isEmpty()) return Optional.empty();

        Comparator<String> specificityComparator = pathMatcher.getPatternComparator(requestPath);
        return orgRoutes.values().stream()
                .filter(GatewayRouteDefinition::active)
                .filter(r -> pathMatches(r.pathPattern(), requestPath))
                .min((a, b) -> specificityComparator.compare(a.pathPattern(), b.pathPattern()));
    }

    public List<GatewayRouteDefinition> listAllLoadedRoutes() {
        return routesByOrg.values().stream()
                .flatMap(m -> m.values().stream())
                .sorted(Comparator.comparing(GatewayRouteDefinition::organizationSlug)
                        .thenComparing(GatewayRouteDefinition::routeId))
                .toList();
    }

    private boolean pathMatches(String pattern, String requestPath) {
        if (pattern == null) return false;
        if (pathMatcher.match(pattern, requestPath)) {
            return true;
        }
        String normalizedPattern = pattern.endsWith("/") ? pattern.substring(0, pattern.length() - 1) : pattern;
        return requestPath.equals(normalizedPattern) || requestPath.startsWith(normalizedPattern + "/");
    }
}
