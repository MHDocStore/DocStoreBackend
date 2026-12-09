package com.qicard.docstore.security.jwt;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/** Rejects cross-origin state-changing requests that carry browser auth cookies. */
@Component
public class CookieCsrfFilter extends OncePerRequestFilter {
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final WebAuthCookieService cookies;
    private final CorsConfigurationSource corsConfigurationSource;

    public CookieCsrfFilter(WebAuthCookieService cookies,
                            CorsConfigurationSource corsConfigurationSource) {
        this.cookies = cookies;
        this.corsConfigurationSource = corsConfigurationSource;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {
        if (!SAFE_METHODS.contains(request.getMethod().toUpperCase(Locale.ROOT))
                && cookies.hasAuthCookie(request)) {
            String origin = request.getHeader("Origin");
            CorsConfiguration configuration = corsConfigurationSource.getCorsConfiguration(request);
            if (origin == null || configuration == null || configuration.checkOrigin(origin) == null) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Cross-origin request rejected");
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
