package in.coderarmy.gatekeeper.management.controller;

import in.coderarmy.gatekeeper.management.dto.responseDto.GatewaySyncRouteDto;
import in.coderarmy.gatekeeper.management.service.RouteService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internal/gateway")
@RequiredArgsConstructor
public class GatewaySyncController {

    private final RouteService routeService;

    @GetMapping("/routes")
    @PreAuthorize("hasAnyRole('GATEWAY_SERVICE', 'PLATFORM_ADMIN')")
    public ResponseEntity<List<GatewaySyncRouteDto>> activeRoutes() {
        return ResponseEntity.ok(routeService.listActiveRoutesForGateway());
    }
}
