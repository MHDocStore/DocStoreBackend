package com.qicard.docstore.security.jwt;

import com.qicard.docstore.modules.auth.dto.response.AuthTokenResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;

/** Issues browser auth tokens only as HttpOnly cookies. */
@Component
public class WebAuthCookieService {
    public static final String ACCESS_COOKIE = "DOCSTORE_ACCESS";
    public static final String REFRESH_COOKIE = "DOCSTORE_REFRESH";
    public static final String REMEMBER_COOKIE = "DOCSTORE_REMEMBER";

    private static final String API_PATH = "/api/v1";
    private static final String AUTH_PATH = "/api/v1/auth";
    private static final Duration ACCESS_TTL = Duration.ofMinutes(15);
    private static final Duration REFRESH_TTL = Duration.ofDays(14);

    public boolean isWebRequest(String platform) {
        return "web".equalsIgnoreCase(platform);
    }

    public void write(HttpServletRequest request, HttpServletResponse response,
                      AuthTokenResponse tokens, boolean rememberMe) {
        boolean secure = request.isSecure()
                || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        add(response, cookie(ACCESS_COOKIE, tokens.getAccessToken(), API_PATH,
                secure, rememberMe ? ACCESS_TTL : null));
        add(response, cookie(REFRESH_COOKIE, tokens.getRefreshToken(), AUTH_PATH,
                secure, rememberMe ? REFRESH_TTL : null));
        add(response, cookie(REMEMBER_COOKIE, rememberMe ? "1" : "0", AUTH_PATH,
                secure, rememberMe ? REFRESH_TTL : null));
        tokens.setAccessToken(null);
        tokens.setRefreshToken(null);
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        boolean secure = request.isSecure()
                || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        add(response, cookie(ACCESS_COOKIE, "", API_PATH, secure, Duration.ZERO));
        add(response, cookie(REFRESH_COOKIE, "", AUTH_PATH, secure, Duration.ZERO));
        add(response, cookie(REMEMBER_COOKIE, "", AUTH_PATH, secure, Duration.ZERO));
    }

    public String refreshToken(HttpServletRequest request) {
        return cookieValue(request, REFRESH_COOKIE);
    }

    public boolean hasAuthCookie(HttpServletRequest request) {
        return cookieValue(request, ACCESS_COOKIE) != null
                || cookieValue(request, REFRESH_COOKIE) != null;
    }

    public boolean rememberMe(HttpServletRequest request) {
        return "1".equals(cookieValue(request, REMEMBER_COOKIE));
    }

    private String cookieValue(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .filter(value -> !value.isBlank())
                .orElse(null);
    }

    private ResponseCookie cookie(String name, String value, String path,
                                  boolean secure, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(path);
        if (maxAge != null) builder.maxAge(maxAge);
        return builder.build();
    }

    private void add(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
