package com.qicard.docstore.config;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Lets the Flutter admin web app (served same-origin as static files from
 * src/main/resources/static — see SecurityConfig) use client-side routing.
 *
 * Without this, a fresh browser load of a deep link like "/dashboard" 404s:
 * Spring's static resource handler only knows about the exact files under
 * static/ (index.html, main.dart.js, ...), and "/dashboard" isn't one of
 * them — only the SPA's own JS router knows how to render it, and that
 * router only runs once index.html has already loaded and executed.
 *
 * The {path:[^\.]*} pattern matches any GET path with no '.' in it, which
 * is exactly the set of "no real static file matches this" SPA routes —
 * every actual static asset (main.dart.js, /assets/foo.png, manifest.json,
 * ...) has an extension and is therefore excluded, so this never shadows
 * real files. It also never shadows the real API: every REST endpoint in
 * this app lives under /api/v1/**, and Spring routes a request to the more
 * specific, literal @GetMapping("/api/v1/...") over this generic pattern.
 *
 * index.html is read and written directly (instead of "forward:/index.html")
 * because a servlet-level forward interacts badly with
 * ContentCachingResponseWrapper in RequestResponseLoggingFilter, which sits
 * outside the Spring Security chain and wraps every response — the forwarded
 * resource write wasn't reliably surviving copyBodyToResponse(), leaving the
 * client with a 200 and an empty body.
 */
@RestController
public class SpaForwardController {

    private final byte[] indexHtml;

    public SpaForwardController() throws IOException {
        this.indexHtml = new ClassPathResource("static/index.html")
                .getContentAsByteArray();
    }

    @GetMapping("/")
    public ResponseEntity<byte[]> forwardIndex() {
        return indexHtmlResponse();
    }

    @GetMapping("/{path:[^\\.]*}")
    public ResponseEntity<byte[]> forwardRoot() {
        return indexHtmlResponse();
    }

    @GetMapping("/**/{path:[^\\.]*}")
    public ResponseEntity<byte[]> forwardNested() {
        return indexHtmlResponse();
    }

    private ResponseEntity<byte[]> indexHtmlResponse() {
        return ResponseEntity.ok()
                .contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8))
                .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, max-age=0, must-revalidate")
                .body(indexHtml);
    }
}
