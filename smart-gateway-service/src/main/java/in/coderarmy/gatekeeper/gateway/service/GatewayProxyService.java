package in.coderarmy.gatekeeper.gateway.service;

import in.coderarmy.gatekeeper.gateway.model.CachedIdempotentResponse;
import in.coderarmy.gatekeeper.gateway.model.GatewayAccessEvent;
import in.coderarmy.gatekeeper.gateway.model.GatewayRouteDefinition;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
public class GatewayProxyService {

    private static final Set<String> MUTATING_METHODS = Set.of("POST", "PUT", "PATCH");

    private final GatewayRouteRegistry routeRegistry;
    private final RedisRateLimiterService rateLimiterService;
    private final IdempotencyService idempotencyService;
    private final HeaderTransformService headerTransformService;
    private final AccessEventPublisher accessEventPublisher;
    private final ConcurrentHashMap<Integer, RestClient> clientByTimeoutMs = new ConcurrentHashMap<>();

    public GatewayProxyService(
            GatewayRouteRegistry routeRegistry,
            RedisRateLimiterService rateLimiterService,
            IdempotencyService idempotencyService,
            HeaderTransformService headerTransformService,
            AccessEventPublisher accessEventPublisher
    ) {
        this.routeRegistry = routeRegistry;
        this.rateLimiterService = rateLimiterService;
        this.idempotencyService = idempotencyService;
        this.headerTransformService = headerTransformService;
        this.accessEventPublisher = accessEventPublisher;
    }

    public ResponseEntity<String> proxy(
            String orgSlug,
            String downstreamPath,
            HttpServletRequest request,
            String body
    ) {
        long startNs = System.nanoTime();
        String method = request.getMethod().toUpperCase();
        String clientIp = extractClientIp(request);
        String correlationId = Optional.ofNullable(request.getHeader("X-Correlation-Id"))
                .filter(v -> !v.isBlank())
                .orElseGet(() -> UUID.randomUUID().toString());

        Optional<GatewayRouteDefinition> matched = routeRegistry.matchRoute(orgSlug, downstreamPath);
        if (matched.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"No active route matched for organization\"}");
        }

        GatewayRouteDefinition route = matched.get();
        if (route.allowedMethods() == null || !route.allowedMethods().contains(method)) {
            emitEvent(orgSlug, route.routeId(), method, downstreamPath, 405, startNs, false, false, clientIp, correlationId);
            return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"HTTP method not allowed for route\"}");
        }

        RedisRateLimiterService.RateLimitDecision limitDecision = rateLimiterService.checkLimit(
                orgSlug, route.routeId(), clientIp, route.requestsPerMinute());

        if (!limitDecision.allowed()) {
            emitEvent(orgSlug, route.routeId(), method, downstreamPath, 429, startNs, true, false, clientIp, correlationId);
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-RateLimit-Limit", String.valueOf(limitDecision.limit()));
            headers.set("X-RateLimit-Remaining", "0");
            headers.set("Retry-After", String.valueOf(limitDecision.retryAfterSeconds()));
            headers.set("X-Correlation-Id", correlationId);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"Rate limit exceeded\"}");
        }

        String idempotencyKey = request.getHeader("Idempotency-Key");
        if (route.idempotencyEnabled() && MUTATING_METHODS.contains(method) && idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<CachedIdempotentResponse> cached =
                    idempotencyService.findCached(orgSlug, route.routeId(), method, idempotencyKey);
            if (cached.isPresent()) {
                CachedIdempotentResponse hit = cached.get();
                HttpHeaders headers = new HttpHeaders();
                if (hit.headers() != null) {
                    hit.headers().forEach(headers::put);
                }
                headers.set("X-Idempotent-Replay", "true");
                headers.set("X-Correlation-Id", correlationId);
                emitEvent(orgSlug, route.routeId(), method, downstreamPath, hit.statusCode(), startNs, false, true, clientIp, correlationId);
                return ResponseEntity.status(hit.statusCode()).headers(headers).body(hit.body());
            }
        }

        URI targetUri = buildTargetUri(route, downstreamPath, request.getQueryString());
        HttpHeaders upstreamHeaders = headerTransformService.buildUpstreamHeaders(
                request, route.headerRules(), orgSlug, correlationId);
        int timeoutMs = route.responseTimeoutMs() != null ? route.responseTimeoutMs() : 5000;
        RestClient client = clientByTimeoutMs.computeIfAbsent(timeoutMs, this::createRestClient);

        try {
            RestClient.RequestBodySpec reqSpec = client.method(HttpMethod.valueOf(method))
                    .uri(targetUri)
                    .headers(h -> h.addAll(upstreamHeaders));

            if (body != null && !body.isEmpty() && !"GET".equals(method) && !"HEAD".equals(method)) {
                reqSpec.body(body);
            }

            ResponseEntity<String> upstreamResponse = reqSpec.retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        // Pass upstream 4xx/5xx directly to caller without throwing
                    })
                    .toEntity(String.class);

            HttpHeaders clientHeaders = headerTransformService.buildClientResponseHeaders(
                    upstreamResponse.getHeaders(), route.headerRules(), correlationId);
            if (limitDecision.limit() > 0) {
                clientHeaders.set("X-RateLimit-Limit", String.valueOf(limitDecision.limit()));
                clientHeaders.set("X-RateLimit-Remaining", String.valueOf(limitDecision.remaining()));
            }

            int status = upstreamResponse.getStatusCode().value();
            String responseBody = upstreamResponse.getBody() != null ? upstreamResponse.getBody() : "";

            if (route.idempotencyEnabled() && MUTATING_METHODS.contains(method)
                    && idempotencyKey != null && !idempotencyKey.isBlank() && status < 500) {
                idempotencyService.save(
                        orgSlug,
                        route.routeId(),
                        method,
                        idempotencyKey,
                        new CachedIdempotentResponse(status, Map.copyOf(clientHeaders), responseBody)
                );
            }

            emitEvent(orgSlug, route.routeId(), method, downstreamPath, status, startNs, false, false, clientIp, correlationId);
            return ResponseEntity.status(status).headers(clientHeaders).body(responseBody);

        } catch (ResourceAccessException ex) {
            boolean isTimeout = ex.getCause() instanceof SocketTimeoutException;
            int status = isTimeout ? 504 : 502;
            emitEvent(orgSlug, route.routeId(), method, downstreamPath, status, startNs, false, false, clientIp, correlationId);
            return ResponseEntity.status(status)
                    .header("X-Correlation-Id", correlationId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(isTimeout ? "{\"error\":\"Upstream gateway timeout\"}" : "{\"error\":\"Upstream service unreachable\"}");
        }
    }

    private RestClient createRestClient(int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.min(timeoutMs, 3000));
        factory.setReadTimeout(timeoutMs);
        return RestClient.builder().requestFactory(factory).build();
    }

    private URI buildTargetUri(GatewayRouteDefinition route, String downstreamPath, String queryString) {
        String base = route.targetBaseUrl().endsWith("/")
                ? route.targetBaseUrl().substring(0, route.targetBaseUrl().length() - 1)
                : route.targetBaseUrl();
        String prefix = route.targetPathPrefix().equals("/") ? "" : route.targetPathPrefix();
        String full = base + prefix + downstreamPath + (queryString != null && !queryString.isBlank() ? "?" + queryString : "");
        return URI.create(full);
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }

    private void emitEvent(
            String orgSlug,
            String routeId,
            String method,
            String path,
            int statusCode,
            long startNs,
            boolean rateLimited,
            boolean idempotentReplay,
            String clientIp,
            String correlationId
    ) {
        long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
        accessEventPublisher.publish(new GatewayAccessEvent(
                orgSlug,
                routeId,
                method,
                path,
                statusCode,
                latencyMs,
                rateLimited,
                idempotentReplay,
                clientIp,
                correlationId,
                Instant.now()
        ));
    }
}
