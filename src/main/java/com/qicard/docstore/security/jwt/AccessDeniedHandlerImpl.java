package com.qicard.docstore.security.jwt;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qicard.docstore.common.constants.ApiErrorCodes;
import com.qicard.docstore.common.utils.TranslationCacheManager;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
public class AccessDeniedHandlerImpl implements AccessDeniedHandler {

    private final ObjectMapper mapper;
    private final TranslationCacheManager translationCacheManager;

    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {

        if (response.isCommitted()) return; // safety guard

        String lang = request.getHeader("lang") != null ? request.getHeader("lang") : "en";
        String translated = translationCacheManager.getCommonTranslationValue(ApiErrorCodes.FORBIDDEN, lang);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN,
                translated != null ? translated : "You do not have permission to access this resource.");
        problem.setType(URI.create("https://docstore.app/problems/forbidden"));
        problem.setTitle("Forbidden");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("timestamp", OffsetDateTime.now());
        problem.setProperty("errorCode", ApiErrorCodes.FORBIDDEN);

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problem);
    }
}
