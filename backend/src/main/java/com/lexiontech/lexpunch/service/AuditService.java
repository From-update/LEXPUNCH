package com.lexiontech.lexpunch.service;

import com.lexiontech.lexpunch.domain.AuditLogEntity;
import com.lexiontech.lexpunch.repository.AuditLogRepository;
import com.lexiontech.lexpunch.security.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public void record(
        UUID companyId,
        String action,
        String entityType,
        UUID entityId,
        Map<String, Object> oldValues,
        Map<String, Object> newValues,
        String reason
    ) {
        TenantContext.ContextData ctx = TenantContext.get();
        AuditLogEntity entry = new AuditLogEntity();
        entry.setCompanyId(companyId != null ? companyId : (ctx != null ? ctx.companyId() : null));
        if (ctx != null) {
            entry.setActorUserId(ctx.userId());
            entry.setActorRole(ctx.roles().stream().findFirst().orElse(null));
        }
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setOldValues(oldValues);
        entry.setNewValues(newValues);
        entry.setReason(reason);
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogEntity> listLogs(UUID companyId, boolean platformAdmin, Pageable pageable) {
        if (platformAdmin && companyId == null) {
            return auditLogRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return auditLogRepository.findByCompanyIdOrderByCreatedAtDesc(companyId, pageable);
    }
}
