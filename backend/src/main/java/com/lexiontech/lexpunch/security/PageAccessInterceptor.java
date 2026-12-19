package com.lexiontech.lexpunch.security;

import com.lexiontech.lexpunch.domain.CompanyEntity;
import com.lexiontech.lexpunch.repository.CompanyRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Component
public class PageAccessInterceptor implements HandlerInterceptor {

    private final CompanyRepository companyRepository;

    public PageAccessInterceptor(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        TenantContext.ContextData ctx = TenantContext.get();
        if (ctx == null || ctx.platformAdmin() || ctx.companyId() == null) {
            return true;
        }

        String requiredPage = resolveRequiredPage(request.getRequestURI());
        if (requiredPage == null) {
            return true;
        }

        UUID companyId = ctx.companyId();
        List<String> enabledPages = companyRepository.findByIdAndDeletedAtIsNull(companyId)
            .map(CompanyEntity::getEnabledPages)
            .orElse(CompanyEntity.ALL_TENANT_PAGES);

        if (!enabledPages.contains(requiredPage)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                "{\"success\":false,\"code\":\"PAGE_ACCESS_DISABLED\",\"message\":\"Access to module '"
                    + requiredPage + "' is disabled for your organization by Super Admin.\"}"
            );
            return false;
        }
        return true;
    }

    static String resolveRequiredPage(String uri) {
        if (uri == null || !uri.startsWith("/api/v1/")) {
            return null;
        }
        String path = uri.substring("/api/v1".length());

        // Core auth, tenant onboarding, biometric device endpoints, and employee self-profile stay accessible
        if (path.startsWith("/auth/")
            || path.startsWith("/companies")
            || path.startsWith("/face/")
            || path.startsWith("/media/")
            || path.equals("/employees/me")
            || path.equals("/subscriptions/plans")
            || path.startsWith("/payments/webhook")) {
            return null;
        }

        if (path.equals("/reports/overview")) return "overview";
        if (path.startsWith("/reports") || path.equals("/attendance/reports")) return "reports";
        if (path.startsWith("/payroll")) return "payroll";
        if (path.startsWith("/branches")) return "branches";
        if (path.startsWith("/departments")) return "departments";
        if (path.startsWith("/employees")) return "employees";
        if (path.startsWith("/shifts")) return "shifts";
        if (path.startsWith("/geofences")) return "geofences";
        if (path.startsWith("/leaves") || path.startsWith("/leave-types")) return "leaves";
        if (path.startsWith("/subscriptions")) return "subscriptions";
        if (path.startsWith("/notifications")) return "notifications";
        if (path.startsWith("/settings")) return "settings";
        if (path.startsWith("/audit-logs")) return "audit_logs";

        // Admin attendance views (while keeping /attendance/check-in, check-out, break, offline-sync, manual-request, me open for mobile employees)
        if (path.startsWith("/attendance/history")
            || path.startsWith("/attendance/punches")
            || path.startsWith("/attendance/exceptions")
            || path.endsWith("/correct")) {
            return "attendance";
        }

        return null;
    }
}
