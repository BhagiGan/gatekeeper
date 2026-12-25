package in.coderarmy.gatekeeper.management.service;

import in.coderarmy.gatekeeper.management.entity.ControlPlaneAuditRecord;
import in.coderarmy.gatekeeper.management.repository.ControlPlaneAuditRecordRepository;
import in.coderarmy.gatekeeper.management.security.TenantSecurityContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final ControlPlaneAuditRecordRepository auditRepository;
    private final TenantSecurityContext securityContext;

    @Transactional(readOnly = true)
    public Page<ControlPlaneAuditRecord> listAuditRecords(int page, int size) {
        PageRequest pageRequest = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)));
        if (securityContext.isPlatformAdmin()) {
            return auditRepository.findAllByOrderByCreatedAtDesc(pageRequest);
        }
        Long orgId = securityContext.currentOrganizationId();
        return auditRepository.findAllByOrganizationIdOrderByCreatedAtDesc(orgId, pageRequest);
    }
}
