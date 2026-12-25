package in.coderarmy.gatekeeper.analytics.repository;

import in.coderarmy.gatekeeper.analytics.document.GatewayAccessLogDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;

public interface GatewayAccessLogRepository extends MongoRepository<GatewayAccessLogDocument, String> {
    Page<GatewayAccessLogDocument> findAllByOrgSlugOrderByTimestampDesc(String orgSlug, Pageable pageable);

    Page<GatewayAccessLogDocument> findAllByOrgSlugAndRouteIdOrderByTimestampDesc(
            String orgSlug, String routeId, Pageable pageable);

    List<GatewayAccessLogDocument> findAllByOrgSlugAndTimestampAfter(String orgSlug, Instant since);
}
