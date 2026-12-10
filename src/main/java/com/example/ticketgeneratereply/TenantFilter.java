package com.example.ticketgeneratereply;

import com.example.ticketgeneratereply.security.TenantAccessService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class TenantFilter extends OncePerRequestFilter {

    private static final String TENANT_HEADER = "X-Tenant-ID";
    private final TenantAccessService tenantAccessService;

    public TenantFilter(TenantAccessService tenantAccessService) {
        this.tenantAccessService = tenantAccessService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (isTenantExemptRequest(request.getMethod(), path)) {
            filterChain.doFilter(request, response);
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Authentication is required.");
            return;
        }

        String tenantId = request.getHeader(TENANT_HEADER);
        if (tenantId == null || tenantId.isBlank()) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Missing required X-Tenant-ID header.");
            return;
        }

        var authorizedTenants = tenantAccessService.getAuthorizedTenants(authentication.getName());
        if (!authorizedTenants.contains(tenantId)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("text/plain;charset=UTF-8");
            response.getWriter().write("Server authenticated account '" + authentication.getName()
                    + "' is not authorized for tenant '" + tenantId + "'. Authorized tenants: "
                    + String.join(", ", authorizedTenants));
            return;
        }

        try {
            TenantContext.setCurrentTenantId(tenantId);
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private boolean isTenantExemptRequest(String method, String path) {
        if (path.equals("/login") || path.equals("/logout") || path.equals("/error")
                || path.equals("/api/dashboard/csrf-token")
                || path.equals("/api/dashboard/session")
                || path.equals("/api/dashboard/tenants")
                || path.startsWith("/api/admin/")
                || path.equals("/api/account-management")
                || path.startsWith("/api/account-management/")) {
            return true;
        }
        if (!"GET".equalsIgnoreCase(method)) {
            return false;
        }

        return path.equals("/") || path.equals("/index.html") || path.equals("/favicon.ico")
                || path.startsWith("/css/") || path.startsWith("/js/")
                || path.startsWith("/static/") || path.startsWith("/webjars/");
    }
}
