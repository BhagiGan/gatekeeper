package in.coderarmy.gatekeeper.management.service;

import in.coderarmy.gatekeeper.management.audit.Audited;
import in.coderarmy.gatekeeper.management.dto.requestDto.CreateOrganizationRequestDto;
import in.coderarmy.gatekeeper.management.dto.requestDto.UpdateOrganizationStatusRequestDto;
import in.coderarmy.gatekeeper.management.dto.responseDto.OrganizationResponseDto;
import in.coderarmy.gatekeeper.management.entity.ManagementUser;
import in.coderarmy.gatekeeper.management.entity.Organization;
import in.coderarmy.gatekeeper.management.entity.Role;
import in.coderarmy.gatekeeper.management.exception.ConflictException;
import in.coderarmy.gatekeeper.management.exception.ResourceNotFoundException;
import in.coderarmy.gatekeeper.management.repository.ManagementUserRepository;
import in.coderarmy.gatekeeper.management.repository.OrganizationRepository;
import in.coderarmy.gatekeeper.management.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final OrganizationRepository organizationRepository;
    private final ManagementUserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    @Audited(action = "CREATE_ORGANIZATION", resourceType = "ORGANIZATION")
    public OrganizationResponseDto createOrganization(CreateOrganizationRequestDto request) {
        String name = request.name().trim();
        String slug = request.slug().trim().toLowerCase();

        if (organizationRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Organization name already exists: " + name);
        }
        if (organizationRepository.existsBySlugIgnoreCase(slug)) {
            throw new ConflictException("Organization slug already exists: " + slug);
        }

        Organization organization = new Organization();
        organization.setName(name);
        organization.setSlug(slug);
        organization.setStatus("ACTIVE");
        Organization saved = organizationRepository.save(organization);

        if (request.adminUsername() != null && !request.adminUsername().isBlank()) {
            if (request.adminPassword() == null || request.adminPassword().isBlank()) {
                throw new IllegalArgumentException("adminPassword is required when adminUsername is provided");
            }
            String adminUsername = request.adminUsername().trim();
            if (userRepository.existsByUsername(adminUsername)) {
                throw new ConflictException("Username already exists: " + adminUsername);
            }
            Role tenantRole = roleRepository.findByName("TENANT_ADMIN")
                    .orElseThrow(() -> new IllegalStateException("TENANT_ADMIN role missing"));

            ManagementUser tenantAdmin = new ManagementUser();
            tenantAdmin.setOrganization(saved);
            tenantAdmin.setRole(tenantRole);
            tenantAdmin.setUsername(adminUsername);
            tenantAdmin.setPasswordHash(passwordEncoder.encode(request.adminPassword()));
            tenantAdmin.setEnabled(true);
            userRepository.save(tenantAdmin);
        }

        return toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<OrganizationResponseDto> listOrganizations() {
        return organizationRepository.findAllByDeletedAtIsNullOrderByCreatedAtDesc()
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationResponseDto getOrganization(Long id) {
        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + id));
        return toDto(org);
    }

    @Transactional
    @Audited(action = "UPDATE_ORGANIZATION_STATUS", resourceType = "ORGANIZATION")
    public OrganizationResponseDto updateStatus(Long id, UpdateOrganizationStatusRequestDto request) {
        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + id));
        org.setStatus(request.status());
        return toDto(organizationRepository.save(org));
    }

    @Transactional
    @Audited(action = "DELETE_ORGANIZATION", resourceType = "ORGANIZATION")
    public void softDelete(Long id) {
        Organization org = organizationRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + id));
        org.setStatus("SUSPENDED");
        org.setDeletedAt(Instant.now());
        organizationRepository.save(org);
    }

    private OrganizationResponseDto toDto(Organization org) {
        return new OrganizationResponseDto(
                org.getId(),
                org.getName(),
                org.getSlug(),
                org.getStatus(),
                org.getCreatedAt(),
                org.getUpdatedAt()
        );
    }
}
