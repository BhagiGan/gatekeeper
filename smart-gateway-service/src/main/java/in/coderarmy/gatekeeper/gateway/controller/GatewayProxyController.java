package in.coderarmy.gatekeeper.gateway.controller;

import in.coderarmy.gatekeeper.gateway.model.GatewayRouteDefinition;
import in.coderarmy.gatekeeper.gateway.service.GatewayProxyService;
import in.coderarmy.gatekeeper.gateway.service.GatewayRouteRegistry;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class GatewayProxyController {

    private final GatewayProxyService proxyService;
    private final GatewayRouteRegistry routeRegistry;

    @RequestMapping("/gw/{orgSlug}/**")
    public ResponseEntity<String> proxyRequest(
            @PathVariable String orgSlug,
            HttpServletRequest request,
            @RequestBody(required = false) String body
    ) {
        String fullUri = request.getRequestURI();
        String prefix = "/gw/" + orgSlug;
        String downstreamPath = fullUri.startsWith(prefix) ? fullUri.substring(prefix.length()) : fullUri;
        if (downstreamPath.isEmpty()) {
            downstreamPath = "/";
        }
        return proxyService.proxy(orgSlug, downstreamPath, request, body);
    }

    @GetMapping("/gateway/routes")
    @PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'GATEWAY_SERVICE')")
    public ResponseEntity<List<GatewayRouteDefinition>> loadedRoutes() {
        return ResponseEntity.ok(routeRegistry.listAllLoadedRoutes());
    }
}
