package com.qicard.docstore.modules.auth.entity;

import org.springframework.core.MethodParameter;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.lang.annotation.*;

/**
 * @CurrentUser — inject the authenticated DocStorePrincipal into any controller method.
 *
 * Usage:
 *   @GetMapping("/merchant/dashboard")
 *   public ResponseEntity<?> dashboard(@CurrentUser DocStorePrincipal user) { ... }
 *
 * Register the resolver in WebMvcConfig.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentUser {

    /**
     * Resolver — registered in WebMvcConfig.
     */
    class Resolver implements HandlerMethodArgumentResolver {

        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(CurrentUser.class)
                    && parameter.getParameterType().equals(DocStorePrincipal.class);
        }

        @Override
        public Object resolveArgument(
                MethodParameter parameter,
                ModelAndViewContainer mavContainer,
                NativeWebRequest webRequest,
                WebDataBinderFactory binderFactory
        ) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !(auth.getPrincipal() instanceof DocStorePrincipal)) {
                throw new IllegalStateException(
                        "@CurrentUser used on unauthenticated endpoint — check SecurityConfig rules"
                );
            }
            return auth.getPrincipal();
        }
    }
}
