package com.qicard.docstore.security.rbac;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.users.enums.UserRole;
import com.qicard.docstore.modules.users.service.UserPermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Locale;

/** Enforces the same feature grants that the Flutter sidebar uses. */
@Component
@RequiredArgsConstructor
public class FeatureAuthorizationInterceptor implements HandlerInterceptor {
    private final UserPermissionService permissions;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof DocStorePrincipal principal)) {
            return true; // Endpoint authentication / role guards remain authoritative.
        }
        // Administrators retain the full access already implied by the role guards.
        if (principal.role() == UserRole.ADMIN) return true;
        String path = request.getRequestURI();
        if (path.equals("/api/v1/merchants") || path.startsWith("/api/v1/merchants/")) {
            String method = request.getMethod().toUpperCase(Locale.ROOT);
            if ("POST".equals(method) && path.endsWith("/create")) {
                permissions.requireFeature(principal.userId(), "ADD_MERCHANT_USER");
            } else if (principal.role() == UserRole.MERCHANT) {
                permissions.requireAnyFeature(principal.userId(), "MERCHANT_STORE_PROFILE", "MERCHANT_SETTINGS");
            } else if ("GET".equals(method)) {
                permissions.requireAnyFeature(principal.userId(),
                        "VIEW_MERCHANTS", "SALES_DASHBOARD", "VIEW_PRODUCTS", "VIEW_ORDERS",
                        "ADMIN_KYC_REVIEW", "FINANCE_STATISTICS", "FINANCE_MERCHANT_SETTLEMENTS");
            } else {
                permissions.requireFeature(principal.userId(), "VIEW_MERCHANTS");
            }
            return true;
        }
        if (path.startsWith("/api/v1/documents/merchant/")) {
            if (principal.role() == UserRole.MERCHANT) {
                permissions.requireAnyFeature(principal.userId(), "MERCHANT_STORE_PROFILE", "MERCHANT_SETTINGS");
            } else if ("POST".equalsIgnoreCase(request.getMethod())) {
                permissions.requireAnyFeature(principal.userId(),
                        "VIEW_MERCHANTS", "ADD_MERCHANT_USER", "ADMIN_KYC_REVIEW");
            } else {
                permissions.requireAnyFeature(principal.userId(), "VIEW_MERCHANTS", "ADMIN_KYC_REVIEW");
            }
            return true;
        }
        if (path.equals("/api/v1/users")) {
            permissions.requireAnyFeature(principal.userId(), "VIEW_ALL_USERS", "VIEW_MERCHANTS");
            return true;
        }
        if (("GET".equalsIgnoreCase(request.getMethod()) || "PUT".equalsIgnoreCase(request.getMethod()))
                && path.equals("/api/v1/users/" + principal.userId())) {
            return true;
        }
        String feature = requiredFeature(request.getMethod(), request.getRequestURI(), principal.role());
        if (feature != null) permissions.requireFeature(principal.userId(), feature);
        return true;
    }

    private String requiredFeature(String method, String path, UserRole role) {
        String verb = method.toUpperCase(Locale.ROOT);

        if (path.equals("/api/v1/merchant/products") || path.startsWith("/api/v1/merchant/products/")) return "MERCHANT_PRODUCTS";
        if (path.startsWith("/api/v1/sales/merchants/") && path.contains("/products")) return "VIEW_PRODUCTS";
        if (path.startsWith("/api/v1/admin/products")) return "VIEW_PRODUCTS";
        if (path.startsWith("/api/v1/products/") && !"GET".equals(verb)) return "VIEW_PRODUCTS";
        if (path.startsWith("/api/v1/catalog/brands/") || path.equals("/api/v1/catalog/brands")) {
            if (!"GET".equals(verb)) return role == UserRole.MERCHANT ? "MERCHANT_PRODUCTS" : "VIEW_PRODUCTS";
        }
        if (path.startsWith("/api/v1/specialities/") || path.equals("/api/v1/specialities")) {
            if (!"GET".equals(verb)) return "VIEW_PRODUCTS";
        }
        if (path.startsWith("/api/v1/merchant/dashboard/")) return "MERCHANT_DASHBOARD";

        if (path.equals("/api/v1/orders/merchant") || path.startsWith("/api/v1/orders/merchant/")) return "MERCHANT_ORDERS";
        if (path.equals("/api/v1/stream/dashboard")) {
            if (role == UserRole.MERCHANT) return "MERCHANT_DASHBOARD";
            if (role == UserRole.SUPPORT) return "SUPPORT_TICKETS";
        }
        if (path.startsWith("/api/v1/stream/orders/")) {
            if (role == UserRole.DOCTOR) return null;
            return role == UserRole.MERCHANT ? "MERCHANT_ORDERS" : "VIEW_ORDERS";
        }
        if (path.equals("/api/v1/orders/admin") || path.startsWith("/api/v1/orders/admin/")) {
            if (path.contains("statistics") || path.contains("merchant-revenue")
                    || path.contains("merchant-payment-split") || path.contains("merchant-status-breakdown")
                    || path.contains("merchant-order-count")) return "FINANCE_STATISTICS";
            return "VIEW_ORDERS";
        }
        if (path.startsWith("/api/v1/merchant/settlements/")) return "MERCHANT_SETTLEMENTS";
        if (path.startsWith("/api/v1/admin/settlements/")) return "FINANCE_MERCHANT_SETTLEMENTS";

        if (path.startsWith("/api/v1/documents/")) {
            if (path.endsWith("/all") || path.contains("/review")) return "ADMIN_KYC_REVIEW";
        }
        if (path.startsWith("/api/v1/admin/notifications/broadcast")) return "ADMIN_BULK_NOTIFICATIONS";

        if (path.equals("/api/v1/support/tickets") || path.startsWith("/api/v1/support/tickets/")) {
            if (role == UserRole.DOCTOR) return null;
            if (role == UserRole.MERCHANT) return "MERCHANT_SUPPORT";
            if (path.endsWith("/mine")) return "MERCHANT_SUPPORT";
            return "SUPPORT_TICKETS";
        }

        if (path.equals("/api/v1/users") || path.startsWith("/api/v1/users/")) {
            if ("POST".equals(verb) && path.equals("/api/v1/users/create")) return "ADD_STAFF_USER";
            return "VIEW_ALL_USERS";
        }
        if (path.startsWith("/api/v1/admin/users/")) return "VIEW_ALL_USERS";
        if (path.equals("/api/v1/permission-groups") || path.startsWith("/api/v1/permission-groups/")) {
            return "VIEW_ALL_USERS";
        }

        return null;
    }
}
