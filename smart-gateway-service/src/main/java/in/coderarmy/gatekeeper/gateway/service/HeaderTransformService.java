package in.coderarmy.gatekeeper.gateway.service;

import in.coderarmy.gatekeeper.gateway.model.HeaderRuleDefinition;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;

@Service
public class HeaderTransformService {

    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
            "host", "content-length", "connection", "keep-alive",
            "proxy-authenticate", "proxy-authorization", "te", "trailers", "transfer-encoding", "upgrade"
    );

    public HttpHeaders buildUpstreamHeaders(
            HttpServletRequest request,
            List<HeaderRuleDefinition> rules,
            String orgSlug,
            String correlationId
    ) {
        HttpHeaders headers = new HttpHeaders();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            if (HOP_BY_HOP_HEADERS.contains(name.toLowerCase())) {
                continue;
            }
            headers.put(name, Collections.list(request.getHeaders(name)));
        }

        headers.set("X-Correlation-Id", correlationId);
        headers.set("X-Forwarded-Org", orgSlug);
        applyRules(headers, rules, "REQUEST");
        return headers;
    }

    public HttpHeaders buildClientResponseHeaders(
            HttpHeaders upstreamHeaders,
            List<HeaderRuleDefinition> rules,
            String correlationId
    ) {
        HttpHeaders headers = new HttpHeaders();
        if (upstreamHeaders != null) {
            upstreamHeaders.forEach((name, values) -> {
                if (!HOP_BY_HOP_HEADERS.contains(name.toLowerCase())) {
                    headers.put(name, values);
                }
            });
        }
        headers.set("X-Correlation-Id", correlationId);
        applyRules(headers, rules, "RESPONSE");
        return headers;
    }

    private void applyRules(HttpHeaders headers, List<HeaderRuleDefinition> rules, String direction) {
        if (rules == null) return;
        for (HeaderRuleDefinition rule : rules) {
            if (!direction.equalsIgnoreCase(rule.direction())) continue;
            String action = rule.action() != null ? rule.action().toUpperCase() : "";
            switch (action) {
                case "ADD" -> {
                    if (rule.headerValue() != null) {
                        headers.add(rule.headerName(), rule.headerValue());
                    }
                }
                case "SET" -> {
                    if (rule.headerValue() != null) {
                        headers.set(rule.headerName(), rule.headerValue());
                    }
                }
                case "REMOVE" -> headers.remove(rule.headerName());
                default -> { }
            }
        }
    }
}
