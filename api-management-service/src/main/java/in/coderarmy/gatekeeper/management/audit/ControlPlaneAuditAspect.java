package in.coderarmy.gatekeeper.management.audit;

import in.coderarmy.gatekeeper.management.entity.ControlPlaneAuditRecord;
import in.coderarmy.gatekeeper.management.repository.ControlPlaneAuditRecordRepository;
import in.coderarmy.gatekeeper.management.security.TenantSecurityContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class ControlPlaneAuditAspect {

    private final ControlPlaneAuditRecordRepository auditRepository;
    private final TenantSecurityContext securityContext;

    @Around("@annotation(audited)")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Object recordAudit(ProceedingJoinPoint joinPoint, Audited audited) throws Throwable {
        long startNs = System.nanoTime();
        String result = "SUCCESS";
        String details = null;

        try {
            Object returnValue = joinPoint.proceed();
            return returnValue;
        } catch (Throwable ex) {
            result = "FAILURE";
            details = ex.getMessage();
            throw ex;
        } finally {
            long durationMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            String resourceId = extractResourceId(joinPoint.getArgs());
            try {
                ControlPlaneAuditRecord record = new ControlPlaneAuditRecord();
                record.setOrganizationId(securityContext.currentOrganizationId());
                record.setActor(securityContext.currentUsername());
                record.setAction(audited.action());
                record.setResourceType(audited.resourceType());
                record.setResourceId(resourceId);
                record.setCorrelationId(UUID.randomUUID().toString());
                record.setDurationMs(durationMs);
                record.setResult(result);
                if (details != null && details.length() > 1900) {
                    details = details.substring(0, 1900);
                }
                record.setDetails(details);
                auditRepository.save(record);
            } catch (Exception auditEx) {
                log.warn("Failed to persist audit record for action {}: {}", audited.action(), auditEx.getMessage());
            }
        }
    }

    private String extractResourceId(Object[] args) {
        if (args == null || args.length == 0 || args[0] == null) {
            return "N/A";
        }
        String raw = String.valueOf(args[0]);
        return raw.length() > 100 ? raw.substring(0, 100) : raw;
    }
}
