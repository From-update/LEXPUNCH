package com.lexiontech.lexpunch.security;

import java.util.Set;
import java.util.UUID;

public final class TenantContext {

    public record ContextData(
        UUID userId,
        UUID companyId,
        UUID employeeId,
        boolean platformAdmin,
        Set<String> roles,
        Set<String> permissions
    ) {}

    private static final ThreadLocal<ContextData> HOLDER = new ThreadLocal<>();

    private TenantContext() {}

    public static void set(ContextData data) {
        HOLDER.set(data);
    }

    public static ContextData get() {
        return HOLDER.get();
    }

    public static UUID getCompanyId() {
        ContextData d = HOLDER.get();
        return d == null ? null : d.companyId();
    }

    public static UUID getUserId() {
        ContextData d = HOLDER.get();
        return d == null ? null : d.userId();
    }

    public static UUID getEmployeeId() {
        ContextData d = HOLDER.get();
        return d == null ? null : d.employeeId();
    }

    public static boolean isPlatformAdmin() {
        ContextData d = HOLDER.get();
        return d != null && d.platformAdmin();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
