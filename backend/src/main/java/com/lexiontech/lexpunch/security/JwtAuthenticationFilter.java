package com.lexiontech.lexpunch.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthenticationFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        try {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                String token = header.substring(7).trim();
                try {
                    Claims claims = jwtService.parseAndValidate(token);
                    UUID userId = UUID.fromString(claims.getSubject());
                    String companyStr = claims.get("companyId", String.class);
                    UUID companyId = companyStr != null ? UUID.fromString(companyStr) : null;
                    String empStr = claims.get("employeeId", String.class);
                    UUID employeeId = empStr != null ? UUID.fromString(empStr) : null;
                    String email = claims.get("email", String.class);
                    boolean platformAdmin = Boolean.TRUE.equals(claims.get("platformAdmin", Boolean.class));
                    Set<String> roles = extractStringSet(claims.get("roles"));
                    Set<String> permissions = extractStringSet(claims.get("permissions"));

                    LexPunchPrincipal principal = new LexPunchPrincipal(
                        userId, companyId, employeeId, email, platformAdmin, roles, permissions
                    );

                    TenantContext.set(new TenantContext.ContextData(
                        userId, companyId, employeeId, platformAdmin, roles, permissions
                    ));

                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                        principal, null, principal.getAuthorities()
                    );
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } catch (JwtException | IllegalArgumentException ex) {
                    SecurityContextHolder.clearContext();
                    TenantContext.clear();
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private Set<String> extractStringSet(Object raw) {
        Set<String> result = new HashSet<>();
        if (raw instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null) {
                    result.add(item.toString());
                }
            }
        }
        return result;
    }
}
