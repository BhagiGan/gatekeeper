package in.coderarmy.gatekeeper.management.service;

import in.coderarmy.gatekeeper.management.audit.Audited;
import in.coderarmy.gatekeeper.management.dto.requestDto.HeaderRuleRequestDto;
import in.coderarmy.gatekeeper.management.dto.requestDto.RouteUpsertRequestDto;
import in.coderarmy.gatekeeper.management.dto.responseDto.*;
import in.coderarmy.gatekeeper.management.entity.ApiRoute;
import in.coderarmy.gatekeeper.management.entity.Organization;
import in.coderarmy.gatekeeper.management.entity.RouteConfigurationVersion;
import in.coderarmy.gatekeeper.management.entity.RouteHeaderRule;
import in.coderarmy.gatekeeper.management.exception.ConflictException;
import in.coderarmy.gatekeeper.management.exception.ResourceNotFoundException;
import in.coderarmy.gatekeeper.management.exception.TenantAccessDeniedException;
import in.coderarmy.gatekeeper.management.repository.ApiRouteRepository;
import in.coderarmy.gatekeeper.management.repository.OrganizationRepository;
import in.coderarmy.gatekeeper.management.repository.RouteConfigurationVersionRepository;
import in.coderarmy.gatekeeper.management.security.TenantSecurityContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RouteService {

    private final ApiRouteRepository routeRepository;
    private final OrganizationRepository organizationRepository;
    private final RouteConfigurationVersionRepository versionRepository;
    private final RouteConfigEventPublisher eventPublisher;
    private final TenantSecurityContext securityContext;
    private final ObjectMapper objectMapper;

    @Transactional
    @Audited(action = "CREATE_ROUTE", resourceType = "API_ROUTE")
    public RouteResponseDto createRoute(RouteUpsertRequestDto request) {
        Long orgId = resolveTargetOrganizationId(request.organizationId());
        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + orgId));

        String normalizedRouteId = request.routeId().trim();
        if (routeRepository.existsByOrganizationIdAndRouteId(org.getId(), normalizedRouteId)) {
            throw new ConflictException("Route already exists for organization: " + normalizedRouteId);
        }

        ApiRoute route = new ApiRoute();
        route.setOrganization(org);
        route.setRouteId(normalizedRouteId);
        route.setConfigurationVersion(1L);
        applyRouteFields(route, request);

        ApiRoute saved = routeRepository.save(route);
        recordVersionAndPublish(saved, "CREATED");
        return toRouteDto(saved);
    }

    @Transactional
    @Audited(action = "UPDATE_ROUTE", resourceType = "API_ROUTE")
    public RouteResponseDto updateRoute(Long routePk, RouteUpsertRequestDto request) {
        ApiRoute route = findAuthorizedRoute(routePk);
        applyRouteFields(route, request);
        route.setConfigurationVersion(route.getConfigurationVersion() + 1L);

        ApiRoute saved = routeRepository.save(route);
        recordVersionAndPublish(saved, "UPDATED");
        return toRouteDto(saved);
    }

    @Transactional
    @Audited(action = "TOGGLE_ROUTE", resourceType = "API_ROUTE")
    public RouteResponseDto toggleRoute(Long routePk, boolean active) {
        ApiRoute route = findAuthorizedRoute(routePk);
        route.setActive(active);
        route.setConfigurationVersion(route.getConfigurationVersion() + 1L);

        ApiRoute saved = routeRepository.save(route);
        recordVersionAndPublish(saved, active ? "ACTIVATED" : "DEACTIVATED");
        return toRouteDto(saved);
    }

    @Transactional
    @Audited(action = "DELETE_ROUTE", resourceType = "API_ROUTE")
    public void deleteRoute(Long routePk) {
        ApiRoute route = findAuthorizedRoute(routePk);
        long nextVersion = route.getConfigurationVersion() + 1L;
        route.setConfigurationVersion(nextVersion);
        route.setActive(false);

        saveVersionSnapshot(route, "DELETED");
        GatewaySyncRouteDto syncDto = toGatewaySyncDto(route);
        routeRepository.delete(route);

        eventPublisher.publish(new RouteConfigEventDto(
                "DELETED",
                route.getOrganization().getSlug(),
                route.getRouteId(),
                nextVersion,
                syncDto,
                Instant.now()
        ));
    }

    @Transactional(readOnly = true)
    public List<RouteResponseDto> listRoutes(Long requestedOrgId) {
        Long orgId = resolveTargetOrganizationId(requestedOrgId);
        return routeRepository.findAllByOrganizationIdOrderByUpdatedAtDesc(orgId)
                .stream()
                .map(this::toRouteDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public RouteResponseDto getRoute(Long routePk) {
        return toRouteDto(findAuthorizedRoute(routePk));
    }

    @Transactional(readOnly = true)
    public List<RouteVersionResponseDto> getRouteVersions(Long routePk) {
        ApiRoute route = findAuthorizedRoute(routePk);
        return versionRepository
                .findAllByOrganizationIdAndRouteIdOrderByVersionNumberDesc(
                        route.getOrganization().getId(), route.getRouteId())
                .stream()
                .map(v -> new RouteVersionResponseDto(
                        v.getId(),
                        v.getOrganization().getId(),
                        v.getRouteId(),
                        v.getVersionNumber(),
                        v.getChangeType(),
                        v.getConfigurationSnapshot(),
                        v.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GatewaySyncRouteDto> listActiveRoutesForGateway() {
        return routeRepository.findAllActiveForGateway().stream()
                .map(this::toGatewaySyncDto)
                .toList();
    }

    private ApiRoute findAuthorizedRoute(Long routePk) {
        ApiRoute route = routeRepository.findWithOrgById(routePk)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found: " + routePk));
        if (!securityContext.isPlatformAdmin()) {
            Long tenantOrgId = securityContext.currentOrganizationId();
            if (tenantOrgId == null || !tenantOrgId.equals(route.getOrganization().getId())) {
                throw new TenantAccessDeniedException("Route belongs to a different organization");
            }
        }
        return route;
    }

    private Long resolveTargetOrganizationId(Long requestedOrgId) {
        if (securityContext.isPlatformAdmin()) {
            if (requestedOrgId == null) {
                throw new IllegalArgumentException("organizationId is required for platform admins");
            }
            return requestedOrgId;
        }
        Long tenantOrgId = securityContext.currentOrganizationId();
        if (tenantOrgId == null) {
            throw new TenantAccessDeniedException("User is not bound to an organization");
        }
        if (requestedOrgId != null && !requestedOrgId.equals(tenantOrgId)) {
            throw new TenantAccessDeniedException("Cannot access another organization's routes");
        }
        return tenantOrgId;
    }

    private void applyRouteFields(ApiRoute route, RouteUpsertRequestDto request) {
        route.setName(request.name().trim());
        route.setPathPattern(normalizePath(request.pathPattern()));
        route.setTargetBaseUrl(stripTrailingSlash(request.targetBaseUrl()));
        route.setTargetPathPrefix(normalizePath(request.targetPathPrefix()));
        route.setRequestsPerMinute(request.requestsPerMinute());
        route.setResponseTimeoutMs(request.responseTimeoutMs() != null ? request.responseTimeoutMs() : 5000);
        route.setIdempotencyEnabled(Boolean.TRUE.equals(request.idempotencyEnabled()));
        route.setActive(request.active() == null || request.active());

        Set<String> methods = request.allowedMethods().stream()
                .map(String::toUpperCase)
                .collect(Collectors.toCollection(HashSet::new));
        route.setAllowedMethods(methods);

        List<RouteHeaderRule> rules = request.headerRules() == null
                ? List.of()
                : request.headerRules().stream().map(this::toHeaderEntity).toList();
        route.replaceHeaderRules(rules);
    }

    private RouteHeaderRule toHeaderEntity(HeaderRuleRequestDto dto) {
        RouteHeaderRule rule = new RouteHeaderRule();
        rule.setDirection(dto.direction().toUpperCase());
        rule.setAction(dto.action().toUpperCase());
        rule.setHeaderName(dto.headerName().trim());
        rule.setHeaderValue(dto.headerValue());
        return rule;
    }

    private void recordVersionAndPublish(ApiRoute route, String changeType) {
        saveVersionSnapshot(route, changeType);
        GatewaySyncRouteDto syncDto = toGatewaySyncDto(route);
        eventPublisher.publish(new RouteConfigEventDto(
                changeType,
                route.getOrganization().getSlug(),
                route.getRouteId(),
                route.getConfigurationVersion(),
                syncDto,
                Instant.now()
        ));
    }

    private void saveVersionSnapshot(ApiRoute route, String changeType) {
        try {
            RouteConfigurationVersion version = new RouteConfigurationVersion();
            version.setOrganization(route.getOrganization());
            version.setRouteId(route.getRouteId());
            version.setVersionNumber(route.getConfigurationVersion());
            version.setChangeType(changeType);
            version.setConfigurationSnapshot(objectMapper.writeValueAsString(toGatewaySyncDto(route)));
            versionRepository.save(version);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize route configuration snapshot", ex);
        }
    }

    private String normalizePath(String path) {
        String trimmed = path.trim();
        return trimmed.startsWith("/") ? trimmed : "/" + trimmed;
    }

    private String stripTrailingSlash(String url) {
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private RouteResponseDto toRouteDto(ApiRoute route) {
        return new RouteResponseDto(
                route.getId(),
                route.getOrganization().getId(),
                route.getOrganization().getSlug(),
                route.getRouteId(),
                route.getName(),
                route.getPathPattern(),
                route.getTargetBaseUrl(),
                route.getTargetPathPrefix(),
                route.getRequestsPerMinute(),
                route.getResponseTimeoutMs(),
                route.isIdempotencyEnabled(),
                route.isActive(),
                route.getConfigurationVersion(),
                Set.copyOf(route.getAllowedMethods()),
                toHeaderDtos(route.getHeaderRules()),
                route.getCreatedAt(),
                route.getUpdatedAt()
        );
    }

    private GatewaySyncRouteDto toGatewaySyncDto(ApiRoute route) {
        return new GatewaySyncRouteDto(
                route.getId(),
                route.getOrganization().getId(),
                route.getOrganization().getSlug(),
                route.getRouteId(),
                route.getPathPattern(),
                route.getTargetBaseUrl(),
                route.getTargetPathPrefix(),
                route.getRequestsPerMinute(),
                route.getResponseTimeoutMs(),
                route.isIdempotencyEnabled(),
                route.isActive(),
                route.getConfigurationVersion(),
                Set.copyOf(route.getAllowedMethods()),
                toHeaderDtos(route.getHeaderRules())
        );
    }

    private List<HeaderRuleResponseDto> toHeaderDtos(List<RouteHeaderRule> rules) {
        return rules.stream()
                .map(r -> new HeaderRuleResponseDto(
                        r.getId(),
                        r.getDirection(),
                        r.getAction(),
                        r.getHeaderName(),
                        r.getHeaderValue()
                ))
                .toList();
    }
}
