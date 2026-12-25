package in.coderarmy.gatekeeper.management.repository;

import in.coderarmy.gatekeeper.management.entity.ApiRoute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApiRouteRepository extends JpaRepository<ApiRoute, Long> {
    List<ApiRoute> findAllByOrganizationIdOrderByUpdatedAtDesc(Long organizationId);
    boolean existsByOrganizationIdAndRouteId(Long organizationId, String routeId);

    @Query("SELECT r FROM ApiRoute r JOIN FETCH r.organization o WHERE r.id = :id AND o.deletedAt IS NULL")
    Optional<ApiRoute> findWithOrgById(@Param("id") Long id);

    @Query("SELECT r FROM ApiRoute r JOIN FETCH r.organization o WHERE r.active = true AND o.status = 'ACTIVE' AND o.deletedAt IS NULL")
    List<ApiRoute> findAllActiveForGateway();
}
