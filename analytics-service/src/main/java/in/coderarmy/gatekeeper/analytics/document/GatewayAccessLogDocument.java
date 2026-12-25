package in.coderarmy.gatekeeper.analytics.document;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "gateway_access_logs")
@CompoundIndexes({
        @CompoundIndex(name = "org_ts_idx", def = "{'orgSlug': 1, 'timestamp': -1}"),
        @CompoundIndex(name = "org_route_ts_idx", def = "{'orgSlug': 1, 'routeId': 1, 'timestamp': -1}")
})
@Getter
@Setter
@NoArgsConstructor
public class GatewayAccessLogDocument {

    @Id
    private String id;

    private String orgSlug;
    private String routeId;
    private String method;
    private String path;
    private int statusCode;
    private long latencyMs;
    private boolean rateLimited;
    private boolean idempotentReplay;
    private String clientIp;
    private String correlationId;
    private Instant timestamp;
}
