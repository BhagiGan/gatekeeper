package in.coderarmy.gatekeeper.management.repository;

import in.coderarmy.gatekeeper.management.entity.ManagementUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ManagementUserRepository extends JpaRepository<ManagementUser, Long> {
    @Query("SELECT u FROM ManagementUser u LEFT JOIN FETCH u.organization JOIN FETCH u.role WHERE u.username = :username")
    Optional<ManagementUser> findWithDetailsByUsername(@Param("username") String username);

    boolean existsByUsername(String username);
    boolean existsByOrganizationId(Long organizationId);
}
