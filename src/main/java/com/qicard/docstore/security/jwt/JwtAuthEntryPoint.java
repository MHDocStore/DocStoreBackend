package com.qicard.docstore.security.jwt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.time.OffsetDateTime;


@Component
@RequiredArgsConstructor
public class JwtAuthEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper mapper;
    private final TranslationCacheManager translationCacheManager;

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        if (response.isCommitted()) return; // safety guard

        String lang = request.getHeader("lang") != null ? request.getHeader("lang") : "en";
        String translated = translationCacheManager.getCommonTranslationValue(ApiErrorCodes.UNAUTHORIZED, lang);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNAUTHORIZED, translated != null ? translated : "Authentication required.");
        problem.setType(URI.create("https://docstore.app/problems/unauthorized"));
        problem.setTitle("Unauthorized");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("timestamp", OffsetDateTime.now());
        problem.setProperty("errorCode", ApiErrorCodes.UNAUTHORIZED);

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problem);
    }
}
