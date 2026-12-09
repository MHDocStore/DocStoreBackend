package com.qicard.docstore.security.jwt;

import com.qicard.docstore.modules.auth.entity.DocStorePrincipal;
import com.qicard.docstore.modules.auth.service.AuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Cookie;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Runs once per request. Extracts a Bearer token or HttpOnly web cookie, verifies it via JwtService,
 * and populates the SecurityContext with a DocStorePrincipal.
 *
 * On failure: clears the context and lets the request continue unauthenticated —
 * downstream, JwtAuthEntryPoint / method-security rejects it if the endpoint
 * requires authentication.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final Set<String> RESTRICTED_PATHS = Set.of(
            "/api/v1/auth/password/change", "/api/v1/auth/logout");

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest  request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain          chain
    ) throws ServletException, IOException {

        String token = extractToken(request);

        if (token != null) {
//            try {
//                DocStorePrincipal principal = jwtService.verify(token);
//                setAuthentication(principal);
//            } catch (JwtException | IllegalArgumentException ignored) {
//                // Invalid / expired token — SecurityContext stays empty, request continues
//                SecurityContextHolder.clearContext();
//            }
            try {
                DocStorePrincipal principal = jwtService.verify(token);
                boolean restricted = principal.scope() == AuthService.JwtScope.PASSWORD_CHANGE_ONLY;
                if (!restricted || RESTRICTED_PATHS.contains(request.getRequestURI())) {
                    setAuthentication(principal);
                }   // otherwise stays unauthenticated, so the request gets 401
            } catch (RuntimeException e) {          // JwtException, bad claims, NPE: all become 401, never 500
                SecurityContextHolder.clearContext();
            }
        }

        chain.doFilter(request, response);
    }

    /** Native clients use Authorization; browsers use HttpOnly cookies. */
    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ") && header.length() > 7) {
            return header.substring(7);
        }
        Cookie[] requestCookies = request.getCookies();
        if (requestCookies == null) return null;
        return Arrays.stream(requestCookies)
                .filter(cookie -> WebAuthCookieService.ACCESS_COOKIE.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank())
                .findFirst()
                .orElse(null);
    }

    private void setAuthentication(DocStorePrincipal principal) {
        List<SimpleGrantedAuthority> authorities = buildAuthorities(principal);

        // Store the full principal as the "principal" so controllers can reach it via
        //   @AuthenticationPrincipal DocStorePrincipal p
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal,   // principal
                null,        // credentials (not needed post-auth)
                authorities
        );

        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    /**
     * Maps a DocStorePrincipal to Spring Security GrantedAuthorities.
     *
     * A PASSWORD_CHANGE_ONLY scoped token gets ONLY the SCOPE_PASSWORD_CHANGE_ONLY
     * authority — no ROLE_* authority — so every hasRole(...)/hasAnyRole(...) check
     * elsewhere in the app fails until the user completes POST /auth/password/change.
     */
    private List<SimpleGrantedAuthority> buildAuthorities(DocStorePrincipal principal) {
        if (principal.scope() == AuthService.JwtScope.PASSWORD_CHANGE_ONLY) {
            return List.of(new SimpleGrantedAuthority("SCOPE_PASSWORD_CHANGE_ONLY"));
        }
        return List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name()));
    }
}
