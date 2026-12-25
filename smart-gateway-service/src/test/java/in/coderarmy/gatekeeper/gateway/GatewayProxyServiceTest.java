package in.coderarmy.gatekeeper.gateway;

import in.coderarmy.gatekeeper.gateway.model.CachedIdempotentResponse;
import in.coderarmy.gatekeeper.gateway.model.GatewayRouteDefinition;
import in.coderarmy.gatekeeper.gateway.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GatewayProxyServiceTest {

    private GatewayRouteRegistry registry;
    private RedisRateLimiterService rateLimiter;
    private IdempotencyService idempotencyService;
    private AccessEventPublisher accessEventPublisher;
    private GatewayProxyService proxyService;

    @BeforeEach
    void setUp() {
        registry = new GatewayRouteRegistry();
        rateLimiter = mock(RedisRateLimiterService.class);
        idempotencyService = mock(IdempotencyService.class);
        accessEventPublisher = mock(AccessEventPublisher.class);
        proxyService = new GatewayProxyService(
                registry,
                rateLimiter,
                idempotencyService,
                new HeaderTransformService(),
                accessEventPublisher
        );

        registry.replaceAll(List.of(new GatewayRouteDefinition(
                1L, 10L, "acme", "payments", "/payments/**",
                "http://localhost:9999", "/api", 5, 2000,
                true, true, 1L, Set.of("GET", "POST"), List.of()
        )));
    }

    @Test
    void returns404WhenRouteDoesNotMatch() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/gw/acme/unknown");
        ResponseEntity<String> res = proxyService.proxy("acme", "/unknown", req, null);
        assertEquals(404, res.getStatusCode().value());
    }

    @Test
    void returns405WhenMethodIsNotAllowed() {
        MockHttpServletRequest req = new MockHttpServletRequest("DELETE", "/gw/acme/payments/1");
        ResponseEntity<String> res = proxyService.proxy("acme", "/payments/1", req, null);
        assertEquals(405, res.getStatusCode().value());
        verify(accessEventPublisher).publish(argThat(e -> e.statusCode() == 405));
    }

    @Test
    void returns429WhenRateLimitExceeded() {
        when(rateLimiter.checkLimit(eq("acme"), eq("payments"), anyString(), eq(5)))
                .thenReturn(new RedisRateLimiterService.RateLimitDecision(false, 5, 0, 42));

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/gw/acme/payments/1");
        ResponseEntity<String> res = proxyService.proxy("acme", "/payments/1", req, null);

        assertEquals(429, res.getStatusCode().value());
        assertEquals("42", res.getHeaders().getFirst("Retry-After"));
        verify(accessEventPublisher).publish(argThat(e -> e.rateLimited() && e.statusCode() == 429));
    }

    @Test
    void replaysCachedResponseOnIdempotentPostRetry() {
        when(rateLimiter.checkLimit(eq("acme"), eq("payments"), anyString(), eq(5)))
                .thenReturn(new RedisRateLimiterService.RateLimitDecision(true, 5, 4, 0));
        when(idempotencyService.findCached("acme", "payments", "POST", "key-123"))
                .thenReturn(Optional.of(new CachedIdempotentResponse(
                        201, Map.of("Content-Type", List.of("application/json")), "{\"tx\":\"ok\"}"
                )));

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/gw/acme/payments");
        req.addHeader("Idempotency-Key", "key-123");

        ResponseEntity<String> res = proxyService.proxy("acme", "/payments", req, "{\"amount\":10}");
        assertEquals(201, res.getStatusCode().value());
        assertEquals("true", res.getHeaders().getFirst("X-Idempotent-Replay"));
        assertEquals("{\"tx\":\"ok\"}", res.getBody());
        verify(accessEventPublisher).publish(argThat(e -> e.idempotentReplay() && e.statusCode() == 201));
    }
}
