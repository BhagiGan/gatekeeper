package in.coderarmy.gatekeeper.management.repository;

import in.coderarmy.gatekeeper.management.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<Organization, Long> {
    Optional<Organization> findBySlugAndDeletedAtIsNull(String slug);
    Optional<Organization> findByIdAndDeletedAtIsNull(Long id);
    List<Organization> findAllByDeletedAtIsNullOrderByCreatedAtDesc();
    boolean existsByNameIgnoreCase(String name);
    boolean existsBySlugIgnoreCase(String slug);
}
