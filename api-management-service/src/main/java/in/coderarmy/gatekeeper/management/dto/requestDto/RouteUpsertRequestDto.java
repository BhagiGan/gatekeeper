package in.coderarmy.gatekeeper.management.dto.requestDto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Set;

public record RouteUpsertRequestDto(
        Long organizationId,

        @NotBlank(message = "routeId is required")
        @Pattern(regexp = "^[a-zA-Z0-9_-]+$", message = "routeId must be alphanumeric, hyphen, or underscore")
        @Size(max = 100)
        String routeId,

        @NotBlank(message = "name is required")
        @Size(max = 200)
        String name,

        @NotBlank(message = "pathPattern is required")
        @Size(max = 500)
        String pathPattern,

        @NotBlank(message = "targetBaseUrl is required")
        @Pattern(regexp = "^https?://.*", message = "targetBaseUrl must start with http:// or https://")
        @Size(max = 1000)
        String targetBaseUrl,

        @NotBlank(message = "targetPathPrefix is required")
        @Size(max = 500)
        String targetPathPrefix,

        @Min(value = 1, message = "requestsPerMinute must be at least 1")
        @Max(value = 1000000, message = "requestsPerMinute is too large")
        Integer requestsPerMinute,

        @Min(value = 100, message = "responseTimeoutMs must be at least 100ms")
        @Max(value = 60000, message = "responseTimeoutMs cannot exceed 60000ms")
        Integer responseTimeoutMs,

        Boolean idempotencyEnabled,

        Boolean active,

        @NotEmpty(message = "At least one allowed HTTP method is required")
        Set<@Pattern(regexp = "^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)$", message = "Unsupported HTTP method") String> allowedMethods,

        @Valid
        List<HeaderRuleRequestDto> headerRules
) {}
