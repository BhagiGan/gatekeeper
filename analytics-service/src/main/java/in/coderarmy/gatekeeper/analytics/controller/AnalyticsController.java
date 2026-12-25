package in.coderarmy.gatekeeper.analytics.controller;

import in.coderarmy.gatekeeper.analytics.document.GatewayAccessLogDocument;
import in.coderarmy.gatekeeper.analytics.dto.responseDto.AnalyticsSummaryDto;
import in.coderarmy.gatekeeper.analytics.service.AnalyticsQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'TENANT_ADMIN')")
public class AnalyticsController {

    private final AnalyticsQueryService analyticsQueryService;

    @GetMapping("/summary")
    public ResponseEntity<AnalyticsSummaryDto> summary(
            @RequestParam String orgSlug,
            @RequestParam(defaultValue = "24") int hours
    ) {
        return ResponseEntity.ok(analyticsQueryService.getSummary(orgSlug, hours));
    }

    @GetMapping("/logs")
    public ResponseEntity<Page<GatewayAccessLogDocument>> logs(
            @RequestParam String orgSlug,
            @RequestParam(required = false) String routeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(analyticsQueryService.getLogs(orgSlug, routeId, page, size));
    }
}
