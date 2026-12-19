package com.lexiontech.lexpunch.security;

import com.lexiontech.lexpunch.common.TenantAccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component("tenantGuard")
public class TenantGuard {

    public UUID requireCompanyId() {
        UUID companyId = TenantContext.getCompanyId();
        if (companyId == null) {
            throw new TenantAccessDeniedException("Authenticated tenant context does not belong to a company.");
        }
        return companyId;
    }

    public UUID resolveScopedCompanyId(UUID requestedCompanyId) {
        if (TenantContext.isPlatformAdmin() && requestedCompanyId != null) {
            return requestedCompanyId;
        }
        UUID ownCompanyId = requireCompanyId();
        if (requestedCompanyId != null && !ownCompanyId.equals(requestedCompanyId)) {
            throw new TenantAccessDeniedException("Cross-company access denied.");
        }
        return ownCompanyId;
    }

    public void assertEntityTenant(UUID entityCompanyId) {
        if (TenantContext.isPlatformAdmin()) {
            return;
        }
        UUID ownCompanyId = requireCompanyId();
        if (entityCompanyId == null || !ownCompanyId.equals(entityCompanyId)) {
            throw new TenantAccessDeniedException("Unauthorized cross-tenant resource access.");
        }
    }

    public UUID requireEmployeeId() {
        UUID empId = TenantContext.getEmployeeId();
        if (empId == null) {
            throw new TenantAccessDeniedException("Current user does not have an employee profile.");
        }
        return empId;
    }

    public boolean hasRole(String roleName) {
        TenantContext.ContextData ctx = TenantContext.get();
        return ctx != null && ctx.roles().contains(roleName);
    }
}
