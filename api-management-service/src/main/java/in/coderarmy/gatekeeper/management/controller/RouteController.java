package in.coderarmy.gatekeeper.management.controller;

import in.coderarmy.gatekeeper.management.dto.requestDto.RouteUpsertRequestDto;
import in.coderarmy.gatekeeper.management.dto.responseDto.RouteResponseDto;
import in.coderarmy.gatekeeper.management.dto.responseDto.RouteVersionResponseDto;
import in.coderarmy.gatekeeper.management.service.RouteService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/routes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'TENANT_ADMIN')")
public class RouteController {

    private final RouteService routeService;

    @PostMapping
    public ResponseEntity<RouteResponseDto> create(@Valid @RequestBody RouteUpsertRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(routeService.createRoute(request));
    }

    @GetMapping
    public ResponseEntity<List<RouteResponseDto>> list(
            @RequestParam(required = false) Long organizationId) {
        return ResponseEntity.ok(routeService.listRoutes(organizationId));
    }

    @GetMapping("/{routePk}")
    public ResponseEntity<RouteResponseDto> get(@PathVariable Long routePk) {
        return ResponseEntity.ok(routeService.getRoute(routePk));
    }

    @PutMapping("/{routePk}")
    public ResponseEntity<RouteResponseDto> update(
            @PathVariable Long routePk,
            @Valid @RequestBody RouteUpsertRequestDto request) {
        return ResponseEntity.ok(routeService.updateRoute(routePk, request));
    }

    @PatchMapping("/{routePk}/toggle")
    public ResponseEntity<RouteResponseDto> toggle(
            @PathVariable Long routePk,
            @RequestParam boolean active) {
        return ResponseEntity.ok(routeService.toggleRoute(routePk, active));
    }

    @DeleteMapping("/{routePk}")
    public ResponseEntity<Void> delete(@PathVariable Long routePk) {
        routeService.deleteRoute(routePk);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{routePk}/versions")
    public ResponseEntity<List<RouteVersionResponseDto>> versions(@PathVariable Long routePk) {
        return ResponseEntity.ok(routeService.getRouteVersions(routePk));
    }
}
