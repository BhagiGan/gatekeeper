package in.coderarmy.gatekeeper.gateway.model;

import java.util.List;
import java.util.Map;

public record CachedIdempotentResponse(
        int statusCode,
        Map<String, List<String>> headers,
        String body
) {}
